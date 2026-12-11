package com.devlambda.mandorla.core.operation;

import java.nio.file.Path;
import java.util.List;

/**
 * A file operation requested by the user. The engine plans it into steps and runs them.
 */
public sealed interface Operation {

   /** Copies each source into {@code targetDirectory} under its own name. */
   record Copy(List<Path> sources, Path targetDirectory) implements Operation {

      public Copy {
         sources = List.copyOf(sources);
      }
   }

   /**
    * Moves each source into {@code targetDirectory}: a rename within one volume, otherwise copy followed by delete
    * of what was copied.
    */
   record Move(List<Path> sources, Path targetDirectory) implements Operation {

      public Move {
         sources = List.copyOf(sources);
      }
   }

   /** Permanently deletes the paths and everything below them. Links are removed, never followed. */
   record Delete(List<Path> paths) implements Operation {

      public Delete {
         paths = List.copyOf(paths);
      }
   }

   record MakeDirectory(Path directory) implements Operation {
   }

   /** Renames {@code source} within its folder. */
   record Rename(Path source, String newName) implements Operation {
   }
}
