package com.devlambda.mandorla.core.fs;

import java.nio.file.FileSystem;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Root directories of a file system (drives on Windows, "/" elsewhere).
 */
public final class Roots {

   private Roots() {
   }

   /**
    * Roots that currently exist as directories. Probing a disconnected network drive can block, so call this off the
    * UI thread when it matters.
    */
   public static List<Path> of(FileSystem fileSystem) {
      List<Path> roots = new ArrayList<>();

      for (Path root : fileSystem.getRootDirectories()) {
         if (Files.isDirectory(root)) {
            roots.add(root);
         }
      }

      return List.copyOf(roots);
   }
}
