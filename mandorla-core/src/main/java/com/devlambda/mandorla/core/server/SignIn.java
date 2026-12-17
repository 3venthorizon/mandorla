package com.devlambda.mandorla.core.server;

import java.util.Optional;

/// What has to be asked while connecting. Each question blocks the worker that asks until there is an answer.
public interface SignIn {

   /// Whether an unknown server with this fingerprint is the right one.
   boolean trusts(Server server, String fingerprint);

   /// `again`: the one before was not accepted. Empty when the user gives up.
   Optional<String> password(Server server, boolean again);

   /// Of our own key file. Empty when the user wants to do without it.
   Optional<String> passphrase(boolean again);
}
