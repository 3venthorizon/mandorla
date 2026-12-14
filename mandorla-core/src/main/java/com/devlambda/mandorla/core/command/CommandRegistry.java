package com.devlambda.mandorla.core.command;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public final class CommandRegistry {

   private final Map<String, Command> byId = new LinkedHashMap<>();
   private final Map<KeyChord, Command> byKey = new LinkedHashMap<>();

   /// A later command replaces an earlier one with the same id, and takes over its keys.
   public void register(Command command) {
      Command previous = byId.put(command.id(), command);
      if (previous != null) {
         previous.keys().forEach(byKey::remove);
      }
      command.keys().forEach(k -> byKey.put(k, command));
   }

   public Optional<Command> find(String id) {
      return Optional.ofNullable(byId.get(id));
   }

   public Optional<Command> forKey(KeyChord chord) {
      return Optional.ofNullable(byKey.get(chord));
   }

   public List<Command> all() {
      return new ArrayList<>(byId.values());
   }
}
