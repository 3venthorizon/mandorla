package com.devlambda.mandorla.ui;

import java.util.Optional;

import javafx.scene.control.TextInputDialog;
import javafx.stage.Window;

/**
 * Asks the user for a file name pattern.
 */
final class PatternPrompt {

   private static final String DEFAULT_PATTERN = "*";

   private PatternPrompt() {
   }

   /** Shows the dialog over {@code owner}, styled like it; empty if the user cancels. */
   static Optional<String> ask(Window owner, String title) {
      TextInputDialog dialog = new TextInputDialog(DEFAULT_PATTERN);
      dialog.initOwner(owner);
      dialog.setTitle(title);
      dialog.setHeaderText(title + " matching (wildcards * and ?, separate several with ; )");
      dialog.setContentText("Pattern:");
      dialog.getDialogPane().getStylesheets().setAll(owner.getScene().getStylesheets());

      return dialog.showAndWait();
   }
}
