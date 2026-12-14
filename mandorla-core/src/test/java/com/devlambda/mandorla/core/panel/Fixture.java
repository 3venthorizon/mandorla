package com.devlambda.mandorla.core.panel;

import com.devlambda.mandorla.core.fs.NioFileSource;
import com.google.common.jimfs.Configuration;
import com.google.common.jimfs.Jimfs;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.FileSystem;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.Executor;

final class Fixture {

   static final Executor DIRECT = Runnable::run;

   final FileSystem fs = Jimfs.newFileSystem(Configuration.unix());
   final NioFileSource source = new NioFileSource(fs);

   Path dir(String path) {
      try {
         return Files.createDirectories(fs.getPath(path));
      } catch (IOException e) {
         throw new UncheckedIOException(e);
      }
   }

   Path file(String path, int bytes) {
      try {
         Path file = fs.getPath(path);
         Files.createDirectories(file.getParent());
         return Files.write(file, new byte[bytes]);
      } catch (IOException e) {
         throw new UncheckedIOException(e);
      }
   }

   PanelModel panel() {
      return new PanelModel(source, DIRECT, DIRECT);
   }
}
