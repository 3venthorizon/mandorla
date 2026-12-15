package com.devlambda.mandorla.ui.view;

import com.devlambda.mandorla.core.command.CommandRegistry;
import com.devlambda.mandorla.core.command.KeyChord;
import com.devlambda.mandorla.core.panel.Workspace;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.TextInputControl;
import javafx.scene.input.KeyEvent;

/// Turns key presses into commands before controls see them. While typing in a text field only function keys
/// are routed, so text editing keys (including Ctrl+C/V/X) keep working there.
public final class KeyRouter {

   private static final Object KEEPS_KEYS = new Object();

   private final CommandRegistry registry;
   private final Workspace workspace;
   private final Runnable afterCommand;

   public KeyRouter(CommandRegistry registry, Workspace workspace, Runnable afterCommand) {
      this.registry = registry;
      this.workspace = workspace;
      this.afterCommand = afterCommand;
   }

   /// Nothing pressed inside `node` is turned into a command: it handles its keys itself.
   static void keepKeys(Node node) {
      node.getProperties().put(KEEPS_KEYS, true);
   }

   static KeyChord chord(KeyEvent event) {
      return new KeyChord(event.getCode().name(), event.isControlDown() || event.isMetaDown(), event.isShiftDown(),
            event.isAltDown());
   }

   public void install(Scene scene) {
      scene.addEventFilter(KeyEvent.KEY_PRESSED, this::pressed);
   }

   private void pressed(KeyEvent event) {
      if (keepsKeys(event.getTarget())) {
         return;
      }
      boolean typing = event.getTarget() instanceof TextInputControl;
      if (typing && !event.getCode().isFunctionKey()) {
         return;
      }
      registry.forKey(chord(event)).filter(c -> c.run(workspace)).ifPresent(c -> consumed(event));
   }

   private static boolean keepsKeys(Object target) {
      for (Node n = target instanceof Node node ? node : null; n != null; n = n.getParent()) {
         if (n.hasProperties() && n.getProperties().containsKey(KEEPS_KEYS)) {
            return true;
         }
      }
      return false;
   }

   private void consumed(KeyEvent event) {
      event.consume();
      afterCommand.run();
   }
}
