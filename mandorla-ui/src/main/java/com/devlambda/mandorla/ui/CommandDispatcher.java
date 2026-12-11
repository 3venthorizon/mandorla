package com.devlambda.mandorla.ui;

import com.devlambda.mandorla.core.command.Command;
import com.devlambda.mandorla.core.command.CommandRegistry;
import com.devlambda.mandorla.core.command.KeyBinding;

import javafx.scene.Scene;
import javafx.scene.control.TextInputControl;
import javafx.scene.input.KeyEvent;

/**
 * Routes key presses to commands. Runs as an event filter so commands win over the default handling of the focused
 * control (Tab traversal, Enter and Backspace in the table). While a text field has focus only function-key
 * bindings are dispatched, so typing and the normal text clipboard keys keep working.
 */
final class CommandDispatcher {

   private final Scene scene;
   private final CommandRegistry registry;

   private CommandDispatcher(Scene scene, CommandRegistry registry) {
      this.scene = scene;
      this.registry = registry;
   }

   static void install(Scene scene, CommandRegistry registry) {
      CommandDispatcher dispatcher = new CommandDispatcher(scene, registry);
      scene.addEventFilter(KeyEvent.KEY_PRESSED, dispatcher::dispatch);
   }

   private void dispatch(KeyEvent event) {
      KeyEvents.toBinding(event)
            .filter(this::allowedInCurrentFocus)
            .flatMap(registry::find)
            .filter(Command::run)
            .ifPresent(command -> event.consume());
   }

   private boolean allowedInCurrentFocus(KeyBinding binding) {
      return !(scene.getFocusOwner() instanceof TextInputControl) || isFunctionKey(binding);
   }

   private boolean isFunctionKey(KeyBinding binding) {
      return binding.key().matches("F\\d{1,2}");
   }
}
