package com.devlambda.mandorla.ui.view;

import com.devlambda.mandorla.ui.View;
import com.devlambda.mandorla.ui.icon.IconSet;
import javafx.scene.Node;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.shape.Circle;

/// Logo, the search box and the settings button.
public final class TopBar implements View {

   private final HBox root = new HBox();

   public TopBar(Node search, IconSet icons) {
      root.getStyleClass().add("top-bar");
      Circle left = new Circle(10, 10, 9);
      Circle right = new Circle(19, 10, 9);
      left.getStyleClass().add("logo-ring");
      right.getStyleClass().add("logo-ring");
      Pane logo = new Pane(left, right);
      logo.getStyleClass().add("logo");

      Region before = new Region();
      Region after = new Region();
      HBox.setHgrow(before, Priority.ALWAYS);
      HBox.setHgrow(after, Priority.ALWAYS);
      root.getChildren().addAll(logo, before, search, after, icons.icon("sliders", 18));
   }

   @Override
   public Node node() {
      return root;
   }
}
