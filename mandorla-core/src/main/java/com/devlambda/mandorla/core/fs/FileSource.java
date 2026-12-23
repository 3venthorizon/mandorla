package com.devlambda.mandorla.core.fs;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

public interface FileSource {

   List<FileEntry> list(Path directory) throws IOException;

   List<Path> roots();

   Optional<Space> space(Path path);

   /// What the user knows a root as: `C:` for `C:\`.
   default String rootName(Path root) {
      String name = root.toString();
      boolean separated = name.length() > 1 && name.endsWith(root.getFileSystem().getSeparator());
      return separated ? name.substring(0, name.length() - 1) : name;
   }

   /// Whether the path is on another computer, where the programs and the trash of this one cannot reach it.
   default boolean remote(Path path) {
      return false;
   }

   /// The archive file that the path lies in; empty outside archives.
   default Optional<Path> container(Path path) {
      return Optional.empty();
   }

   /// Whether nothing at the path can be changed, created or deleted.
   default boolean readOnly(Path path) {
      return false;
   }

   /// `listener` runs when `roots` has another result.
   default void onRootsChanged(Runnable listener) {
      return;
   }

   record Space(long total, long free) {

      public double usedFraction() {
         return total <= 0 ? 0 : (double) (total - free) / total;
      }
   }
}
