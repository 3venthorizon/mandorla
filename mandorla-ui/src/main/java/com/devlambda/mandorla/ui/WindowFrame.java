package com.devlambda.mandorla.ui;

import javafx.beans.value.ObservableValue;
import javafx.geometry.Dimension2D;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.layout.Background;
import javafx.scene.layout.HeaderBar;
import javafx.scene.layout.Region;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.stage.Window;

/// Draws the app up to the window's top edge. The OS still supplies the window buttons, at its usual place, and
/// moving, resizing and snapping; where it cannot, the window gets an ordinary title bar.
///
/// This is a preview feature of JavaFX 25, and everything that depends on it is in this class.
public final class WindowFrame {

   /// There the window buttons are the system's own, which leave with full screen.
   private static final boolean MAC = System.getProperty("os.name").startsWith("Mac");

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
      HeaderBar bar = new HeaderBar(leading, center, trailing);
      if (!MAC) new FullScreenClearance(bar, trailing);
      return bar;
   }

   /// Whether the window that shows `node` fills the screen.
   public static ObservableValue<Boolean> fullScreen(Node node) {
      return node.sceneProperty().flatMap(Scene::windowProperty).flatMap(WindowFrame::fullScreen).orElse(false);
   }

   private static ObservableValue<Boolean> fullScreen(Window window) {
      return window instanceof Stage stage ? stage.fullScreenProperty() : null;
   }

   /// The window buttons are drawn dark or light depending on the scene's fill, not on the stylesheet.
   private static void fill(Scene scene, Background background) {
      if (background != null && !background.getFills().isEmpty()) {
         scene.setFill(background.getFills().getFirst().getFill());
      }
   }

   /// In full screen the bar stops keeping clear of the window buttons, which JavaFX still draws, so the space they
   /// took before is kept free here.
   private static final class FullScreenClearance {

      private final Node trailing;
      private final ObservableValue<Boolean> fullScreen;
      private double buttonsWidth;

      FullScreenClearance(HeaderBar bar, Node trailing) {
         this.trailing = trailing;
         fullScreen = fullScreen(bar);
         bar.rightSystemInsetProperty().subscribe(this::insetChanged);
         fullScreen.subscribe(this::update);
      }

      private void insetChanged(Dimension2D inset) {
         if (inset.getWidth() > 0) buttonsWidth = inset.getWidth();
      }

      private void update(boolean full) {
         HeaderBar.setMargin(trailing, full ? new Insets(0, buttonsWidth, 0, 0) : null);
      }
   }
}
