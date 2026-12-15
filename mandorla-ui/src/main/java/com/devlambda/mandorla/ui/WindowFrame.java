package com.devlambda.mandorla.ui;

import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.layout.Background;
import javafx.scene.layout.HeaderBar;
import javafx.scene.layout.Region;
import javafx.stage.Stage;
import javafx.stage.StageStyle;

/// Draws the app up to the window's top edge. The OS still supplies the window buttons, at its usual place, and
/// moving, resizing and snapping; where it cannot, the window gets an ordinary title bar.
///
/// This is a preview feature of JavaFX 25, and everything that depends on it is in this class.
public final class WindowFrame {

   private WindowFrame() {
   }

   /// To be called before JavaFX starts, which reads these only once.
   public static void allowPreview() {
      System.setProperty("javafx.enablePreview", "true");
      System.setProperty("javafx.suppressPreviewWarning", "true");
   }

   /// To be called before the stage is shown. `headerHeight` is that of the bar made by `header`.
   public static void extend(Stage stage, Scene scene, double headerHeight) {
      stage.initStyle(StageStyle.EXTENDED);
      HeaderBar.setPrefButtonHeight(stage, headerHeight);
      Region root = (Region) scene.getRoot();
      fill(scene, root.getBackground());
      root.backgroundProperty().addListener((o, was, now) -> fill(scene, now));
   }

   /// Keeps clear of the window buttons, and moves the window when dragged beside the given nodes.
   public static Region header(Node leading, Node center, Node trailing) {
      return new HeaderBar(leading, center, trailing);
   }

   /// The window buttons are drawn dark or light depending on the scene's fill, not on the stylesheet.
   private static void fill(Scene scene, Background background) {
      if (background != null && !background.getFills().isEmpty()) {
         scene.setFill(background.getFills().getFirst().getFill());
      }
   }
}
