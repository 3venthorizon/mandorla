package com.devlambda.mandorla.sftp;

import java.security.KeyPair;
import java.util.List;
import java.util.Optional;

/// Kept in memory only, to sign in again after the connection was lost.
record Credentials(List<KeyPair> keys, Optional<String> password) {

   static Credentials of(List<KeyPair> keys) {
      return new Credentials(keys, Optional.empty());
   }

   static Credentials of(String password) {
      return new Credentials(List.of(), Optional.of(password));
   }

   @Override
   public String toString() {
      return "Credentials";
   }
}
