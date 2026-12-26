package com.devlambda.mandorla.sftp;

import com.devlambda.mandorla.core.fs.UnixPath;

import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.file.LinkOption;
import java.nio.file.Path;

final class RemotePath extends UnixPath {

   private final RemoteFileSystem files;

   RemotePath(RemoteFileSystem files, String text) {
      super(text);
      this.files = files;
   }

   @Override
   public RemoteFileSystem getFileSystem() {
      return files;
   }

   @Override
   public URI toUri() {
      try {
         return new URI("sftp", files.server().user(), files.server().host(), files.server().port(),
               toAbsolutePath().toString(), null, null);
      } catch (URISyntaxException e) {
         throw new IllegalStateException(e);
      }
   }

   @Override
   public Path toRealPath(LinkOption... options) throws IOException {
      return files.realPath(this);
   }

   @Override
   protected RemotePath at(String other) {
      return new RemotePath(files, other);
   }
}
