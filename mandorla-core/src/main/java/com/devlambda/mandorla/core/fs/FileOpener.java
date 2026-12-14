package com.devlambda.mandorla.core.fs;

import java.nio.file.Path;

@FunctionalInterface
public interface FileOpener {

   void open(Path file);
}
