package com.devlambda.mandorla.core.fs;

import java.io.IOException;
import java.nio.file.DirectoryIteratorException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * Lists a directory in batches so a caller can show the first entries of a huge folder before the rest is read.
 * Blocking; run it off the UI thread.
 */
public class DirectoryService {

   public static final int DEFAULT_BATCH_SIZE = 500;

   public DirectoryService() {
   }

   /**
    * Reads the entries of {@code directory} and hands them to {@code sink} in batches of at most {@code batchSize}.
    * Entries that cannot be read (removed meanwhile, access denied) are skipped. Stops quietly as soon as
    * {@code cancelled} returns true.
    *
    * @throws IOException if the directory itself cannot be opened or iterated
    */
   public void list(Path directory, int batchSize, Consumer<List<FsEntry>> sink, BooleanSupplier cancelled)
         throws IOException {
      List<FsEntry> batch = new ArrayList<>(batchSize);

      try (DirectoryStream<Path> stream = Files.newDirectoryStream(directory)) {
         for (Path child : stream) {
            if (cancelled.getAsBoolean()) {
               return;
            }

            addIfReadable(batch, child);

            if (batch.size() >= batchSize) {
               sink.accept(List.copyOf(batch));
               batch.clear();
            }
         }
      } catch (DirectoryIteratorException e) {
         throw e.getCause();
      }

      if (!batch.isEmpty() && !cancelled.getAsBoolean()) {
         sink.accept(List.copyOf(batch));
      }
   }

   private void addIfReadable(List<FsEntry> batch, Path child) {
      try {
         batch.add(FsEntry.read(child));
      } catch (IOException e) {
         // The entry vanished or is unreadable; the listing continues without it.
      }
   }
}
