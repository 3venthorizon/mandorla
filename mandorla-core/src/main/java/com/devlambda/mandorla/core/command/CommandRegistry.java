package com.devlambda.mandorla.core.command;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * All commands of the application, looked up by id or key binding. A key binding belongs to at most one command.
 */
public class CommandRegistry {

   private final Map<String, Command> byId = new LinkedHashMap<>();
   private final Map<KeyBinding, Command> byBinding = new LinkedHashMap<>();

   public CommandRegistry() {
   }

   /**
    * @throws IllegalArgumentException if the id or one of the key bindings is already taken
    */
   public void register(Command command) {
      if (byId.containsKey(command.id())) {
         throw new IllegalArgumentException("Duplicate command id: " + command.id());
      }

      for (KeyBinding binding : command.bindings()) {
         Command owner = byBinding.get(binding);

         if (owner != null) {
            throw new IllegalArgumentException(binding + " is already bound to " + owner.id());
         }
      }

      byId.put(command.id(), command);
      command.bindings().forEach(binding -> byBinding.put(binding, command));
   }

   public Optional<Command> find(String id) {
      return Optional.ofNullable(byId.get(id));
   }

   public Optional<Command> find(KeyBinding binding) {
      return Optional.ofNullable(byBinding.get(binding));
   }

   public Collection<Command> all() {
      return List.copyOf(byId.values());
   }
}
