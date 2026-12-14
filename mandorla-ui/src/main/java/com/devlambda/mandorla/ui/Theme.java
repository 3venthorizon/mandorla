package com.devlambda.mandorla.ui;

import javafx.application.ColorScheme;
import javafx.application.Platform;
import javafx.scene.Scene;

import java.util.Objects;

/// Light and dark are colour tokens only (`light.css`, `dark.css`) on top of the shared rules in `base.css`.
public enum Theme {
   LIGHT("light.css"), DARK("dark.css");

   private final String stylesheet;

   Theme(String stylesheet) {
      this.stylesheet = stylesheet;
   }

   public static Theme fromSystem() {
      return Platform.getPreferences().getColorScheme() == ColorScheme.DARK ? DARK : LIGHT;
   }

   public void apply(Scene scene) {
      scene.getStylesheets().setAll(url("base.css"), url(stylesheet));
   }

   /// Applies the OS colour scheme now and whenever it changes.
   public static void followSystem(Scene scene) {
      fromSystem().apply(scene);
      Platform.getPreferences().colorSchemeProperty().addListener((o, was, now) -> fromSystem().apply(scene));
   }

   private static String url(String name) {
      return Objects.requireNonNull(Theme.class.getResource("css/" + name), name).toExternalForm();
   }
}
