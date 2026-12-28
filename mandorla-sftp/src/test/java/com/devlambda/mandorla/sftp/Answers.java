package com.devlambda.mandorla.sftp;

import com.devlambda.mandorla.core.server.Server;
import com.devlambda.mandorla.core.server.SignIn;

import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Optional;

/// Types the given passwords one after the other, and gives up when there are none left.
final class Answers implements SignIn {

   final List<String> asked = new ArrayList<>();
   boolean trust = true;
   Optional<Path> keyFile = Optional.empty();
   private final Deque<String> typed;

   Answers(String... typed) {
      this.typed = new ArrayDeque<>(List.of(typed));
   }

   @Override
   public boolean trusts(Server server, String fingerprint) {
      asked.add("trust");
      return trust;
   }

   @Override
   public boolean unencrypted(Server server) {
      throw new AssertionError();
   }

   @Override
   public Optional<String> password(Server server, boolean again) {
      asked.add(again ? "password again" : "password");
      return Optional.ofNullable(typed.poll());
   }

   @Override
   public Optional<Path> keyFile(Server server) {
      return keyFile;
   }

   @Override
   public Optional<String> passphrase(String name, boolean again) {
      asked.add(again ? "passphrase again" : "passphrase");
      return Optional.ofNullable(typed.poll());
   }
}
