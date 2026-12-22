package com.devlambda.mandorla.core.stats;

import com.devlambda.mandorla.core.fs.FileEntry;
import com.devlambda.mandorla.core.fs.FileSource;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicBoolean;

/// Lists everything below a folder, on `io`, and hands what it finds to `ui` in batches as it goes. It does not
/// follow links, and it does not look into hidden folders unless they are shown.
public final class Survey {

   public static final int CAP = 500_000;
   private static final long BATCH_NANOS = 250_000_000L;

   private final AtomicBoolean cancelled = new AtomicBoolean();

   private Survey() {
   }

   public static Survey start(FileSource source, Path root, boolean hidden, Executor io, Executor ui,
         Listener listener) {
      Survey survey = new Survey();
      io.execute(() -> survey.walk(source, root, hidden, ui, listener));
      return survey;
   }

   /// No batch is handed over after this, not even one already on its way to `ui`.
   public void cancel() {
      cancelled.set(true);
   }

   private void walk(FileSource source, Path root, boolean hidden, Executor ui, Listener listener) {
      Deque<Path> folders = new ArrayDeque<>();
      folders.add(root);
      List<FileEntry> batch = new ArrayList<>();
      int count = 0;
      int unreadable = 0;
      long sent = System.nanoTime();
      boolean capped = false;
      while (!folders.isEmpty() && !cancelled.get() && !capped) {
         List<FileEntry> listed;
         try {
            listed = source.list(folders.poll());
         } catch (IOException | RuntimeException e) {
            unreadable++;
            continue;
         }
         for (FileEntry entry : listed) {
            if (count == CAP) {
               capped = true;
               break;
            }
            batch.add(entry);
            count++;
            if (entry.directory() && !entry.link() && (hidden || !entry.hidden())) folders.add(entry.path());
         }
         if (System.nanoTime() - sent > BATCH_NANOS) {
            send(ui, listener, batch, new Progress(count, unreadable, false, false));
            batch = new ArrayList<>();
            sent = System.nanoTime();
         }
      }
      send(ui, listener, batch, new Progress(count, unreadable, true, capped));
   }

   private void send(Executor ui, Listener listener, List<FileEntry> batch, Progress progress) {
      if (cancelled.get()) return;
      List<FileEntry> found = List.copyOf(batch);
      ui.execute(() -> hand(listener, found, progress));
   }

   private void hand(Listener listener, List<FileEntry> found, Progress progress) {
      if (!cancelled.get()) listener.found(found, progress);
   }

   /// `done` is also set when the walk was stopped at `CAP`, which `capped` tells.
   public record Progress(int count, int unreadable, boolean done, boolean capped) {
   }

   @FunctionalInterface
   public interface Listener {

      void found(List<FileEntry> batch, Progress progress);
   }
}
