package com.devlambda.mandorla.ui;

import java.net.URL;

import javafx.application.ColorScheme;
import javafx.application.Platform;
import javafx.scene.Scene;

/**
 * Applies the base stylesheet plus the light or dark theme, following the operating system's color scheme.
 */
final class ThemeManager {

   private static final String BASE = "css/base.css";
   private static final String LIGHT = "css/light.css";
   private static final String DARK = "css/dark.css";

   private final Scene scene;

   ThemeManager(Scene scene) {
      this.scene = scene;
   }

   void install() {
      Platform.Preferences preferences = Platform.getPreferences();
      apply(preferences.getColorScheme());
      preferences.colorSchemeProperty().addListener((observable, previous, scheme) -> apply(scheme));
   }

   private void apply(ColorScheme scheme) {
      String theme = scheme == ColorScheme.DARK ? DARK : LIGHT;
      scene.getStylesheets().setAll(resource(BASE), resource(theme));
   }

   private String resource(String path) {
      URL url = ThemeManager.class.getResource(path);

      return url.toExternalForm();
   }
}
