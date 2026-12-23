package com.devlambda.mandorla.core.fs;

import java.io.IOException;
import java.nio.file.Path;

/// Opens archives, so that they can be entered like folders. What is inside them can only be read.
public interface Archives {

   /// Opens nothing.
   Archives NONE = new Archives() {

      @Override
      public boolean opens(Path file) {
         return false;
      }

      @Override
      public Path open(Path file) throws IOException {
         throw new IOException("Archives cannot be opened");
      }

      @Override
      public Path extract(Path inside) throws IOException {
         throw new IOException("Archives cannot be opened");
      }
   };

   /// Whether Enter goes into the file rather than opening it, as told by its name.
   boolean opens(Path file);

   /// The root of the archive, whatever its name, as long as its content is one that can be read. Slow: not for the
   /// UI thread.
   Path open(Path file) throws IOException;

   /// Copies a file from an archive to this computer, where programs can open it; returns the copy.
   Path extract(Path inside) throws IOException;
}
