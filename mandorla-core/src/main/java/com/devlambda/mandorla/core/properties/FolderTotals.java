package com.devlambda.mandorla.core.properties;

import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/// Counts what is below some folders, without following links: they count as files of their own size.
/// The folders themselves are not counted.
public final class FolderTotals {

   private static final long INTERVAL = 100_000_000;

   private final BooleanSupplier stopped;
   private final Consumer<Totals> progress;
   private long files;
   private long folders;
   private long bytes;
   private int unreadable;
   private long reported = System.nanoTime();

   private FolderTotals(BooleanSupplier stopped, Consumer<Totals> progress) {
      this.stopped = stopped;
      this.progress = progress;
   }

   /// Reports to `progress` now and then while counting, and once more with the result, which it also returns.
   /// Throws `CancellationException` as soon as `stopped` says so.
   public static Totals count(List<Path> folders, BooleanSupplier stopped, Consumer<Totals> progress) {
      FolderTotals totals = new FolderTotals(stopped, progress);
      for (Path folder : folders) {
         totals.walk(folder);
      }
      Totals result = totals.current(true);
      progress.accept(result);
      return result;
   }

   private void walk(Path folder) {
      try {
         Files.walkFileTree(folder, new Visitor(folder));
      } catch (IOException e) {
         unreadable++;
      }
   }

   private void visited() {
      if (stopped.getAsBoolean()) throw new CancellationException();
      long now = System.nanoTime();
      if (now - reported >= INTERVAL) {
         reported = now;
         progress.accept(current(false));
      }
   }

   private Totals current(boolean complete) {
      return new Totals(files, folders, bytes, unreadable, complete);
   }

   /// `unreadable` counts the folders whose contents could not be listed, and the files that could not be read.
   public record Totals(long files, long folders, long bytes, int unreadable, boolean complete) {
   }

   private final class Visitor extends SimpleFileVisitor<Path> {

      private final Path root;

      Visitor(Path root) {
         this.root = root;
      }

      @Override
      public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
         if (!dir.equals(root)) folders++;
         visited();
         return FileVisitResult.CONTINUE;
      }

      @Override
      public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
         files++;
         bytes += attrs.size();
         visited();
         return FileVisitResult.CONTINUE;
      }

      @Override
      public FileVisitResult visitFileFailed(Path file, IOException exc) {
         unreadable++;
         visited();
         return FileVisitResult.CONTINUE;
      }

      @Override
      public FileVisitResult postVisitDirectory(Path dir, IOException exc) {
         if (exc != null) unreadable++;
         return FileVisitResult.CONTINUE;
      }
   }
}
