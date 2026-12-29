package com.devlambda.mandorla.app;

import com.devlambda.mandorla.ui.WindowFrame;
import javafx.application.Application;

import java.io.IOException;
import java.util.Arrays;
import java.util.Optional;

/// Separate from `Main` because JavaFX starts before the `main` method of an `Application` runs, which is too late
/// for `allowPreview`, and slower than handing over to a copy that already runs.
public final class Launcher {

   private Launcher() {
   }

   public static void main(String[] given) {
      String[] args = WindowsArguments.original(given);
      // Only the installed or unpacked app, as a build of the source should start beside it. Scripted runs and
      // other settings files go their own way too.
      boolean single = System.getProperty("jpackage.app-path") != null && Arrays.stream(args)
            .noneMatch(a -> a.startsWith("--snapshot=") || a.startsWith("--keys=") || a.startsWith("--settings="));
      if (single) {
         Optional<SingleInstance> instance = claim(Main.opened(Arrays.asList(args)));
         if (instance.isEmpty()) return;
         Main.instance = instance.get();
      }
      WindowFrame.allowPreview();
      Application.launch(Main.class, args);
   }

   /// A settings folder that cannot be written to is no reason not to start.
   private static Optional<SingleInstance> claim(Optional<String> path) {
      try {
         return SingleInstance.claim(Main.settingsFolder(), path);
      } catch (IOException _) {
         return Optional.of(SingleInstance.NONE);
      }
   }
}
