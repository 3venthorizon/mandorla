package com.devlambda.mandorla.core.server;

import com.devlambda.mandorla.core.fs.FileSource;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Optional;

/// Connects to servers. All methods may take long, so they are called on a worker. The messages of their exceptions
/// are shown to the user.
public interface Servers {

   /// Signs in, unless it is connected already. Throws a `CancellationException` when the user gives up.
   Connected connect(Server server, SignIn questions) throws IOException;

   /// Files that are being copied fail. Paths on the server work again after the next `connect`.
   void disconnect(Server server);

   /// Whether there is a key file of our own already, which another server then only has to accept.
   boolean hasKey();

   /// Makes the server accept our key file, which is made first if there is none. `passphrase` is for a new one.
   /// Fails unless signing in with it was tried and worked.
   void setUpKey(Server server, Optional<String> passphrase) throws IOException;

   /// `home` is the user's own folder there. `byPassword`: the user had to type one.
   record Connected(Server server, FileSource source, Path home, boolean byPassword) {
   }
}
