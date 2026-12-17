package com.devlambda.mandorla.sftp;

import java.io.IOException;
import java.security.PublicKey;
import java.util.Optional;

/// The server may be another one than expected, so nothing was sent to it.
final class ServerKeyException extends IOException {

   private static final long serialVersionUID = 1L;

   private final transient PublicKey unknown;

   private ServerKeyException(String message, PublicKey unknown) {
      super(message);
      this.unknown = unknown;
   }

   static ServerKeyException unknown(PublicKey key) {
      return new ServerKeyException("The server is not known yet", key);
   }

   static ServerKeyException refused(String message) {
      return new ServerKeyException(message, null);
   }

   /// The key to ask the user about; empty if the server must not be trusted.
   Optional<PublicKey> unknownKey() {
      return Optional.ofNullable(unknown);
   }
}
