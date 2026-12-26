package com.devlambda.mandorla.ftp;

import java.nio.file.FileSystemException;

/// The server did not do it, for the reason it gave.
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
