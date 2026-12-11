package com.devlambda.mandorla.ui;

import java.util.List;

import com.devlambda.mandorla.core.command.Command;
import com.devlambda.mandorla.core.command.CommandRegistry;

import javafx.scene.control.Button;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;

/**
 * The F1 to F10 button strip. A button shows its key and the command bound to it, and runs that command when
 * clicked; keys without a command stay disabled.
 */
final class KeyBar extends HBox {

   private static final List<Slot> SLOTS = List.of(
         new Slot("F1", "Help", null),
         new Slot("F2", "Rename", "file.rename"),
         new Slot("F3", "View", null),
         new Slot("F4", "Edit", null),
         new Slot("F5", "Copy", "file.copy"),
         new Slot("F6", "Move", "file.move"),
         new Slot("F7", "Folder", "file.mkdir"),
         new Slot("F8", "Delete", "file.delete"),
         new Slot("F9", "Menu", null),
         new Slot("F10", "Quit", null));

   KeyBar(CommandRegistry registry, Runnable afterClick) {
      getStyleClass().add("key-bar");

      for (int i = 0; i < SLOTS.size(); i++) {
         Slot slot = SLOTS.get(i);
         Button button = new Button(slot.key() + " " + slot.label());
         button.setFocusTraversable(false);
         button.setMaxWidth(Double.MAX_VALUE);
         button.setDisable(slot.commandId() == null);
         button.setOnAction(event -> run(registry, slot, afterClick));

         if (i == SLOTS.size() - 1) {
            button.getStyleClass().add("last");
         }

         HBox.setHgrow(button, Priority.ALWAYS);
         getChildren().add(button);
      }
   }

   private void run(CommandRegistry registry, Slot slot, Runnable afterClick) {
      registry.find(slot.commandId()).ifPresent(Command::run);
      afterClick.run();
   }

   private record Slot(String key, String label, String commandId) {
   }
}
