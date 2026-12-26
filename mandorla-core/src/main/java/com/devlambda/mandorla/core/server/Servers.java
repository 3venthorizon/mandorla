package com.devlambda.mandorla.core.server;

import com.devlambda.mandorla.core.fs.FileSource;

import java.io.IOException;
import java.nio.file.Path;

/// Connects to servers. All methods may take long, so they are called on a worker. The messages of their exceptions
/// are shown to the user.
public interface Servers {

   /// Signs in, unless it is connected already. Throws a `CancellationException` when the user gives up.
   Connected connect(Server server, SignIn questions) throws IOException;

   /// Files that are being copied fail. Paths on the server work again after the next `connect`.
   void disconnect(Server server);

   /// `home` is the user's own folder there. `byPassword`: one was asked for.
   record Connected(Server server, FileSource source, Path home, boolean byPassword) {
   }
}
