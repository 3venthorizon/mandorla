package com.devlambda.mandorla.ui.view;

import com.devlambda.mandorla.core.command.CommandRegistry;
import com.devlambda.mandorla.core.command.KeyChord;
import com.devlambda.mandorla.core.panel.Workspace;
import javafx.scene.Scene;
import javafx.scene.control.TextInputControl;
import javafx.scene.input.KeyEvent;

/// Turns key presses into commands before controls see them. While typing in a text field only function keys
/// are routed, so text editing keys (including Ctrl+C/V/X) keep working there. A prompt card gets all its keys.
public final class KeyRouter {

   private final CommandRegistry registry;
   private final Workspace workspace;
   private final Runnable afterCommand;

   public KeyRouter(CommandRegistry registry, Workspace workspace, Runnable afterCommand) {
      this.registry = registry;
      this.workspace = workspace;
      this.afterCommand = afterCommand;
   }

   public void install(Scene scene) {
      scene.addEventFilter(KeyEvent.KEY_PRESSED, this::pressed);
   }

   private void pressed(KeyEvent event) {
      if (PromptCard.contains(event.getTarget())) {
         return;
      }
      boolean typing = event.getTarget() instanceof TextInputControl;
      if (typing && !event.getCode().isFunctionKey()) {
         return;
      }
      KeyChord chord = new KeyChord(event.getCode().name(), event.isControlDown() || event.isMetaDown(),
            event.isShiftDown(), event.isAltDown());
      registry.forKey(chord).filter(c -> c.run(workspace)).ifPresent(c -> consumed(event));
   }

   private void consumed(KeyEvent event) {
      event.consume();
      afterCommand.run();
   }
}
