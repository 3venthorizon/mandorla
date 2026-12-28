package com.devlambda.mandorla.core.server;

import java.nio.file.Path;
import java.util.Optional;

/// What has to be asked while connecting. Each question blocks the worker that asks until there is an answer.
public interface SignIn {

   /// Whether an unknown server with this fingerprint is the right one.
   boolean trusts(Server server, String fingerprint);

   /// Whether to go on with a server that offers no encryption, so that others on the network can read everything.
   boolean unencrypted(Server server);

   /// `again`: the one before was not accepted. Empty when the user gives up.
   Optional<String> password(Server server, boolean again);

   /// The key file that the user chose for this server, to be tried before the usual ones.
   Optional<Path> keyFile(Server server);

   /// Empty when the user wants to do without this key file.
   Optional<String> passphrase(String keyFile, boolean again);
}
