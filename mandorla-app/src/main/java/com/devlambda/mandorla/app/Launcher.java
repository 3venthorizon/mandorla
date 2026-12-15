package com.devlambda.mandorla.app;

import com.devlambda.mandorla.ui.WindowFrame;
import javafx.application.Application;

/// Separate from `Main` because JavaFX starts before the `main` method of an `Application` runs, which is too late
/// for `allowPreview`.
public final class Launcher {

   private Launcher() {
   }

   public static void main(String[] args) {
      WindowFrame.allowPreview();
      Application.launch(Main.class, args);
   }
}
