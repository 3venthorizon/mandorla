package com.devlambda.mandorla.ui.view;

import com.devlambda.mandorla.ui.View;
import javafx.scene.Node;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;

import java.util.function.DoubleSupplier;

/// The gap beside a region, dragged to change that region's width; double-click restores the initial width.
/// `SplitPane` is avoided on purpose: it redistributes space over several layout passes.
public final class ResizeHandle implements View {

   private final Region target;
   private final double direction;
   private final double initialWidth;
   private final DoubleSupplier slack;
   private final Region root = new Region();
   private double pressX;
   private double pressWidth;
   private double maxWidth;

   /// `slack` is how much wider the target may become before its neighbours would fall below their minimum.
   public ResizeHandle(Region target, boolean targetOnLeft, double initialWidth, DoubleSupplier slack) {
      this.target = target;
      this.direction = targetOnLeft ? 1 : -1;
      this.initialWidth = initialWidth;
      this.slack = slack;
      target.setPrefWidth(initialWidth);
      root.getStyleClass().add("resize-handle");
      root.setOnMousePressed(this::pressed);
      root.setOnMouseDragged(this::dragged);
      root.setOnMouseClicked(this::clicked);
   }

   @Override
   public Node node() {
      return root;
   }

   private void pressed(MouseEvent event) {
      pressX = event.getSceneX();
      pressWidth = target.getWidth();
      maxWidth = pressWidth + Math.max(0, slack.getAsDouble());
   }

   private void dragged(MouseEvent event) {
      resize(pressWidth + direction * (event.getSceneX() - pressX));
   }

   private void clicked(MouseEvent event) {
      if (event.getClickCount() == 2) {
         resize(initialWidth);
      }
   }

   private void resize(double width) {
      target.setPrefWidth(Math.max(target.getMinWidth(), Math.min(width, maxWidth)));
   }
}
