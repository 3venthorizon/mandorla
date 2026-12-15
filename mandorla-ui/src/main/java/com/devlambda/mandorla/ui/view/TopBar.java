package com.devlambda.mandorla.ui.view;

import com.devlambda.mandorla.ui.View;
import com.devlambda.mandorla.ui.WindowFrame;
import com.devlambda.mandorla.ui.icon.IconSet;
import javafx.scene.Node;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.shape.Circle;

/// Logo, the search box and the settings button; also the title bar of the window.
public final class TopBar implements View {

   public static final double HEIGHT = 48;

   private final Region root;

   public TopBar(Node search, IconSet icons) {
      Circle left = new Circle(10, 10, 9);
      Circle right = new Circle(19, 10, 9);
      left.getStyleClass().add("logo-ring");
      right.getStyleClass().add("logo-ring");
      Pane logo = new Pane(left, right);
      logo.getStyleClass().add("logo");

      root = WindowFrame.header(logo, search, icons.icon("sliders", 18));
      root.getStyleClass().add("top-bar");
      root.setMinHeight(HEIGHT);
      root.setPrefHeight(HEIGHT);
   }

   @Override
   public Node node() {
      return root;
   }
}
