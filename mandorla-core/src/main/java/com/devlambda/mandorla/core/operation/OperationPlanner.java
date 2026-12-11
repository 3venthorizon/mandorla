package com.devlambda.mandorla.core.operation;

import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NotDirectoryException;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.List;

/**
 * Turns an {@link Operation} into a {@link Plan}. Looks at the file system (walks folders, compares volumes) but
 * changes nothing.
 */
final class OperationPlanner {

   private OperationPlanner() {
   }

   /**
    * @throws IllegalArgumentException if the request makes no sense (a folder into itself, an invalid name)
    * @throws IOException if the file system cannot be read
    */
   static Plan plan(Operation operation) throws IOException {
      List<Step> steps = new ArrayList<>();

      switch (operation) {
         case Operation.Copy copy -> planCopy(copy, steps);
         case Operation.Move move -> planMove(move, steps);
         case Operation.Delete delete -> planDelete(delete, steps);
         case Operation.MakeDirectory make -> steps.add(new Step.CreateDirectory(absolute(make.directory())));
         case Operation.Rename rename -> planRename(rename, steps);
      }

      long totalBytes = steps.stream().mapToLong(OperationPlanner::bytesOf).sum();

      return new Plan(List.copyOf(steps), totalBytes);
   }

   private static void planCopy(Operation.Copy copy, List<Step> steps) throws IOException {
      Path targetDirectory = requireDirectory(copy.targetDirectory());

      for (Path raw : copy.sources()) {
         Path source = absolute(raw);
         Path target = targetFor(source, targetDirectory);
         addCopySteps(source, target, steps);
      }
   }

   private static void planMove(Operation.Move move, List<Step> steps) throws IOException {
      Path targetDirectory = requireDirectory(move.targetDirectory());

      for (Path raw : move.sources()) {
         Path source = absolute(raw);
         Path target = targetFor(source, targetDirectory);

         if (canRename(source, target)) {
            steps.add(new Step.MoveEntry(source, target));
         } else {
            addCopySteps(source, target, steps);
            addDeleteSteps(source, true, steps);
         }
      }
   }

   private static void planDelete(Operation.Delete delete, List<Step> steps) throws IOException {
      for (Path path : delete.paths()) {
         addDeleteSteps(absolute(path), false, steps);
      }
   }

   private static void planRename(Operation.Rename rename, List<Step> steps) {
      String name = rename.newName();

      if (name.isBlank() || name.contains("/") || name.contains("\\") || ".".equals(name) || "..".equals(name)) {
         throw new IllegalArgumentException("Not a valid file name: '" + name + "'");
      }

      Path source = absolute(rename.source());
      Path target = source.resolveSibling(name);

      if (source.equals(target)) {
         throw new IllegalArgumentException("The name is unchanged: " + name);
      }

      steps.add(new Step.MoveEntry(source, target));
   }

   private static Path requireDirectory(Path directory) throws IOException {
      Path absolute = absolute(directory);

      if (!Files.isDirectory(absolute)) {
         throw new NotDirectoryException(absolute.toString());
      }

      return absolute;
   }

   private static Path targetFor(Path source, Path targetDirectory) {
      Path fileName = source.getFileName();

      if (fileName == null) {
         throw new IllegalArgumentException("A root cannot be copied or moved: " + source);
      }

      Path target = targetDirectory.resolve(fileName.toString());

      if (source.equals(target)) {
         throw new IllegalArgumentException("Source and target are the same: " + source);
      }

      if (Files.isDirectory(source, LinkOption.NOFOLLOW_LINKS) && targetDirectory.startsWith(source)) {
         throw new IllegalArgumentException("A folder cannot be copied or moved into itself: " + source);
      }

      return target;
   }

   /** A move can be a rename when both are on one volume and no existing folder has to be merged into. */
   private static boolean canRename(Path source, Path target) {
      boolean mergesFolders = Files.isDirectory(source, LinkOption.NOFOLLOW_LINKS)
            && Files.isDirectory(target, LinkOption.NOFOLLOW_LINKS);

      return !mergesFolders && sameVolume(source, target.getParent());
   }

   private static boolean sameVolume(Path first, Path second) {
      try {
         return Files.getFileStore(first).equals(Files.getFileStore(second));
      } catch (IOException e) {
         return false;
      }
   }

   private static void addCopySteps(Path source, Path target, List<Step> steps) throws IOException {
      Files.walkFileTree(source, new SimpleFileVisitor<Path>() {

         @Override
         public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attributes) {
            steps.add(new Step.CreateDirectory(resolveRelative(target, source.relativize(dir))));

            return FileVisitResult.CONTINUE;
         }

         @Override
         public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) {
            Path copy = resolveRelative(target, source.relativize(file));
            steps.add(new Step.CopyEntry(file, copy, attributes.isSymbolicLink() ? 0 : attributes.size()));

            return FileVisitResult.CONTINUE;
         }
      });
   }

   private static void addDeleteSteps(Path root, boolean afterCopy, List<Step> steps) throws IOException {
      Files.walkFileTree(root, new SimpleFileVisitor<Path>() {

         @Override
         public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) {
            steps.add(new Step.DeleteEntry(file, afterCopy));

            return FileVisitResult.CONTINUE;
         }

         @Override
         public FileVisitResult postVisitDirectory(Path dir, IOException error) throws IOException {
            if (error != null) {
               throw error;
            }

            steps.add(new Step.DeleteEntry(dir, afterCopy));

            return FileVisitResult.CONTINUE;
         }
      });
   }

   /** Appends the name elements of {@code relative} to {@code base}; works across file systems. */
   private static Path resolveRelative(Path base, Path relative) {
      Path result = base;

      for (Path name : relative) {
         if (!name.toString().isEmpty()) {
            result = result.resolve(name.toString());
         }
      }

      return result;
   }

   private static Path absolute(Path path) {
      return path.toAbsolutePath().normalize();
   }

   private static long bytesOf(Step step) {
      return step instanceof Step.CopyEntry copy ? copy.size() : 0;
   }
}
