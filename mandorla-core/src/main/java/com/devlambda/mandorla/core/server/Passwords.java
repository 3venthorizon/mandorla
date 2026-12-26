package com.devlambda.mandorla.core.server;

import java.io.IOException;
import java.util.Optional;

/// Where this computer keeps passwords for its user. All methods may take long, so they are called on a worker.
public interface Passwords {

   Passwords NONE = new Passwords() {

      @Override
      public boolean available() {
         return false;
      }

      @Override
      public Optional<String> find(Server server) {
         return Optional.empty();
      }

      @Override
      public void save(Server server, String password) throws IOException {
         throw new IOException("This computer has no place for passwords");
      }

      @Override
      public void forget(Server server) {
         return;
      }
   };

   /// Whether `save` can be offered.
   boolean available();

   Optional<String> find(Server server);

   void save(Server server, String password) throws IOException;

   void forget(Server server) throws IOException;
}
