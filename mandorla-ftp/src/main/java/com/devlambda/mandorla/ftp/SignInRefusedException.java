package com.devlambda.mandorla.ftp;

import java.io.IOException;

/// The server is there, but did not accept the user or the password.
final class SignInRefusedException extends IOException {

   private static final long serialVersionUID = 1L;

   SignInRefusedException(String reason) {
      super(reason);
   }
}
