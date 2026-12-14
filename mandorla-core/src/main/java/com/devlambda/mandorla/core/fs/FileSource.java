package com.devlambda.mandorla.core.fs;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

public interface FileSource {

   List<FileEntry> list(Path directory) throws IOException;

   List<Path> roots();

   Optional<Space> space(Path path);

   record Space(long total, long free) {

      public double usedFraction() {
         return total <= 0 ? 0 : (double) (total - free) / total;
      }
   }
}
