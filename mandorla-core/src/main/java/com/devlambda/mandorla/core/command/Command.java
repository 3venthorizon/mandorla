package com.devlambda.mandorla.core.command;

import java.util.Arrays;
import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * Something the user can trigger: a key, a key bar button, a menu entry or a palette entry. Not to be confused with
 * the reversible steps of the operation engine.
 */
public record Command(String id, String title, List<KeyBinding> bindings, BooleanSupplier enabledWhen,
      Runnable action) {

   public Command {
      bindings = List.copyOf(bindings);
   }

   /** An always-enabled command with the given key bindings (parsed with {@link KeyBinding#parse}). */
   public static Command of(String id, String title, Runnable action, String... bindings) {
      return new Command(id, title, Arrays.stream(bindings).map(KeyBinding::parse).toList(), () -> true, action);
   }

   public Command enabledWhen(BooleanSupplier condition) {
      return new Command(id, title, bindings, condition, action);
   }

   public boolean isEnabled() {
      return enabledWhen.getAsBoolean();
   }

   /** Runs the action if the command is enabled; returns whether it ran. */
   public boolean run() {
      if (!isEnabled()) {
         return false;
      }

      action.run();

      return true;
   }
}
