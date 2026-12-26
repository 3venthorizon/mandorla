package com.devlambda.mandorla.ftp;

import java.io.IOException;
import java.util.Optional;

/// The server may be another one than expected, so nothing was sent to it.
final class CertificateProblem extends IOException {

   private static final long serialVersionUID = 1L;

   private final String unknown;

   private CertificateProblem(String message, String unknown) {
      super(message);
      this.unknown = unknown;
   }

   static CertificateProblem unknown(String fingerprint) {
      return new CertificateProblem("The server is not known yet", fingerprint);
   }

   static CertificateProblem refused(String message) {
      return new CertificateProblem(message, null);
   }

   /// The fingerprint to ask the user about; empty if the server must not be trusted.
   Optional<String> unknownFingerprint() {
      return Optional.ofNullable(unknown);
   }
}
