package com.devlambda.mandorla.core.operation;

import java.io.IOException;
import java.nio.file.Path;

@FunctionalInterface
public interface Trash {

   /// Must fail rather than delete permanently when the file could not be recovered afterwards.
   void moveToTrash(Path path) throws IOException;
}
