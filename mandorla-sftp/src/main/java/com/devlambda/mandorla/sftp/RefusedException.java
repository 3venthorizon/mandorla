package com.devlambda.mandorla.sftp;

import java.nio.file.FileSystemException;

/// The server did not do it and did not say why, as is usual with SFTP.
final class RefusedException extends FileSystemException {

   private static final long serialVersionUID = 1L;

   RefusedException(String file, String reason) {
      super(file, null, reason);
   }

   @Override
   public String getMessage() {
      return getReason();
   }
}
