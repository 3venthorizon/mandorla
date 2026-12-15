package com.devlambda.mandorla.core.tools;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

/// Other programs the app hands work to. They are started, not waited for.
public interface Tools {

   /// Does what the operating system does by default: runs a program or script, opens anything else in the
   /// program for its type.
   void open(Path file) throws IOException;

   /// Must open the files for editing and never run them, whatever their type.
   void edit(List<Path> files) throws IOException;

   void openTerminal(Path folder) throws IOException;
}
