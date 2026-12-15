package com.devlambda.mandorla.core.operation;

import java.io.IOException;
import java.nio.file.AccessDeniedException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.DosFileAttributeView;
import java.util.ArrayList;
import java.util.List;

/// Deletes the sources of one job for good. Links and junctions are removed themselves, never what they point to.
/// What cannot be deleted is reported and the rest continues.
final class Deletion {

   private final Job job;

   Deletion(Job job) {
      this.job = job;
   }

   void run() {
      job.sources().forEach(s -> job.addTotal(count(s)));
      job.sources().forEach(this::delete);
   }

   /// Returns whether it is gone, so that its folder may go too.
   private boolean delete(Path path) {
      job.checkCancelled();
      try {
         boolean empty = true;
         for (Path child : isRealFolder(path) ? children(path) : List.<Path>of()) {
            empty &= delete(child);
         }
         if (empty) {
            remove(path);
         }
         return empty;
      } catch (IOException e) {
         job.fail(path, e);
         return false;
      } finally {
         job.advance(1);
      }
   }

   private long count(Path path) {
      job.checkCancelled();
      try {
         long count = 1;
         for (Path child : isRealFolder(path) ? children(path) : List.<Path>of()) {
            count += count(child);
         }
         return count;
      } catch (IOException e) {
         return 1;
      }
   }

   private static boolean isRealFolder(Path path) throws IOException {
      BasicFileAttributes attributes = Files.readAttributes(path, BasicFileAttributes.class,
            LinkOption.NOFOLLOW_LINKS);
      return attributes.isDirectory() && !attributes.isOther() && !attributes.isSymbolicLink();
   }

   static void remove(Path path) throws IOException {
      try {
         Files.delete(path);
      } catch (AccessDeniedException e) {
         // Windows refuses to delete read-only files; Explorer does it all the same.
         DosFileAttributeView dos = Files.getFileAttributeView(path, DosFileAttributeView.class);
         if (dos == null || !dos.readAttributes().isReadOnly()) {
            throw e;
         }
         dos.setReadOnly(false);
         Files.delete(path);
      }
   }

   static List<Path> children(Path directory) throws IOException {
      List<Path> children = new ArrayList<>();
      try (DirectoryStream<Path> stream = Files.newDirectoryStream(directory)) {
         for (Path child : stream) {
            children.add(child);
         }
      }
      return children;
   }
}
