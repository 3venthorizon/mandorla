package com.devlambda.mandorla.core.operation;

import java.nio.file.Path;

/**
 * One unit of work of a plan: a single file, link or folder.
 */
sealed interface Step {

   /** Creates a folder; an existing folder is fine (contents merge). */
   record CreateDirectory(Path target) implements Step {
   }

   /** Copies a file or link (never a folder; folders are {@link CreateDirectory} steps). */
   record CopyEntry(Path source, Path target, long size) implements Step {
   }

   /** Renames within one volume. */
   record MoveEntry(Path source, Path target) implements Step {
   }

   /**
    * Deletes a file, link or empty folder. With {@code afterCopy} it is the cleanup of a copying move: it is skipped
    * for entries that were not copied, and a folder that is not empty (because something was skipped) is left alone.
    */
   record DeleteEntry(Path path, boolean afterCopy) implements Step {
   }
}
