package com.devlambda.mandorla.ftp;

import com.devlambda.mandorla.core.fs.UnixPath;
import com.devlambda.mandorla.core.server.Server;

import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.Locale;

final class FtpPath extends UnixPath {

   private final FtpFileSystem files;

   FtpPath(FtpFileSystem files, String text) {
      super(text);
      this.files = files;
   }

   @Override
   public FtpFileSystem getFileSystem() {
      return files;
   }

   @Override
   public URI toUri() {
      Server server = files.server();
      try {
         return new URI(server.protocol().name().toLowerCase(Locale.ROOT), server.user(), server.host(),
               server.port(), toAbsolutePath().toString(), null, null);
      } catch (URISyntaxException e) {
         throw new IllegalStateException(e);
      }
   }

   @Override
   public Path toRealPath(LinkOption... options) throws IOException {
      return files.realPath(this);
   }

   @Override
   protected FtpPath at(String other) {
      return new FtpPath(files, other);
   }
}
