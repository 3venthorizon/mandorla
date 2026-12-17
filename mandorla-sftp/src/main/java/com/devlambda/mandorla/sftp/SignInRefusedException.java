package com.devlambda.mandorla.sftp;

import java.io.IOException;

/// The server is there, but accepted neither the keys nor the password.
final class SignInRefusedException extends IOException {

   private static final long serialVersionUID = 1L;

   SignInRefusedException(Throwable cause) {
      super("The server did not accept the sign-in", cause);
   }
}
