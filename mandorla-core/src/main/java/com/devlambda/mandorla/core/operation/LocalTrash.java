package com.devlambda.mandorla.core.operation;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Optional;
import java.util.function.Predicate;

/// Keeps files on servers, which have no trash, away from the trash of this computer.
public final class LocalTrash implements Trash {

   private static final String NONE = "There is no trash on a server";

   private final Trash trash;
   private final Predicate<Path> remote;

   public LocalTrash(Trash trash, Predicate<Path> remote) {
      this.trash = trash;
      this.remote = remote;
   }

   @Override
   public Optional<String> objection(Path path) {
      return remote.test(path) ? Optional.of(NONE) : trash.objection(path);
   }

   @Override
   public void moveToTrash(Path path) throws IOException {
      if (remote.test(path)) throw new IOException(NONE);
      trash.moveToTrash(path);
   }

   @Override
   public String name() {
      return trash.name();
   }
}
