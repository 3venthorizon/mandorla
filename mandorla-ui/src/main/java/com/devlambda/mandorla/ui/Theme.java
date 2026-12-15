package com.devlambda.mandorla.ui;

import com.devlambda.mandorla.core.settings.Preferences;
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

   /// Applies what the user chose, now and whenever that or the OS colour scheme changes.
   public static void follow(Preferences preferences, Scene scene) {
      chosen(preferences).apply(scene);
      preferences.onChanged(() -> chosen(preferences).apply(scene));
      Platform.getPreferences().colorSchemeProperty()
            .addListener((o, was, now) -> chosen(preferences).apply(scene));
   }

   private static Theme chosen(Preferences preferences) {
      return switch (preferences.theme()) {
         case SYSTEM -> fromSystem();
         case LIGHT -> LIGHT;
         case DARK -> DARK;
      };
   }

   private static String url(String name) {
      return Objects.requireNonNull(Theme.class.getResource("css/" + name), name).toExternalForm();
   }
}
