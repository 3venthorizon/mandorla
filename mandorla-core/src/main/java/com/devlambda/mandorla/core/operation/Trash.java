package com.devlambda.mandorla.core.operation;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Optional;

@FunctionalInterface
public interface Trash {

   /// Must fail rather than delete permanently when the file could not be recovered afterwards.
   void moveToTrash(Path path) throws IOException;

   /// Why the trash cannot take this file, so that deleting it permanently is the only way; empty if it can.
   /// Runs on a worker and may take a while for a large folder.
   default Optional<String> objection(Path path) {
      return Optional.empty();
   }

   /// What the user knows it as.
   default String name() {
      return "Recycle Bin";
   }
}
