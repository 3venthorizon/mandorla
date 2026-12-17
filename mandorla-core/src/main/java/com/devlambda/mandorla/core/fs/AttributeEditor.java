package com.devlambda.mandorla.core.fs;

import java.io.IOException;
import java.nio.file.Path;

/// Reads and changes the Unix attributes of one file. The messages of its exceptions are shown to the user.
public interface AttributeEditor {

   UnixAttributes read(Path path) throws IOException;

   void setMode(Path path, int mode) throws IOException;

   /// `owner` is a name or a number, like `group` below.
   void setOwner(Path path, String owner) throws IOException;

   void setGroup(Path path, String group) throws IOException;
}
