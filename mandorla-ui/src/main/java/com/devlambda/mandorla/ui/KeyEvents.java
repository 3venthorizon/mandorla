package com.devlambda.mandorla.ui;

import java.util.Optional;

import com.devlambda.mandorla.core.command.KeyBinding;

import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;

/**
 * Translates JavaFX key events into toolkit-neutral {@link KeyBinding}s. {@code mod} is true for Ctrl or the
 * Windows/Command key; key names are the {@link KeyCode} names without underscores.
 */
final class KeyEvents {

   private KeyEvents() {
   }

   /** Empty for events that carry no usable key (a bare modifier press, or an undefined key). */
   static Optional<KeyBinding> toBinding(KeyEvent event) {
      KeyCode code = event.getCode();

      if (code == null || code == KeyCode.UNDEFINED || code.isModifierKey()) {
         return Optional.empty();
      }

      boolean mod = event.isControlDown() || event.isMetaDown();

      return Optional.of(new KeyBinding(mod, event.isShiftDown(), event.isAltDown(), code.name().replace("_", "")));
   }
}
