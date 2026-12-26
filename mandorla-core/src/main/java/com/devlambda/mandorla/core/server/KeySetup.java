package com.devlambda.mandorla.core.server;

import java.io.IOException;
import java.util.Optional;

/// Signing in with a key file of our own in place of a password, which only SFTP knows. The methods may take long.
public interface KeySetup {

   /// Whether there is a key file of our own already, which another server then only has to accept.
   boolean hasKey();

   /// Makes the server accept our key file, which is made first if there is none. `passphrase` is for a new one.
   /// Fails unless signing in with it was tried and worked.
   void setUpKey(Server server, Optional<String> passphrase) throws IOException;
}
