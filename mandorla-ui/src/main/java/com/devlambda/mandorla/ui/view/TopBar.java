package com.devlambda.mandorla.ui.view;

import com.devlambda.mandorla.ui.View;
import com.devlambda.mandorla.ui.WindowFrame;
import javafx.scene.Node;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.shape.Circle;

/// Logo, the search box and the buttons for servers and settings; also the title bar of the window.
public final class TopBar implements View {

   public static final double HEIGHT = 48;

   private final Region root;

   public TopBar(Node search, Node... buttons) {
      Circle left = new Circle(10, 10, 9);
      Circle right = new Circle(19, 10, 9);
      left.getStyleClass().add("logo-ring");
      right.getStyleClass().add("logo-ring");
      Pane logo = new Pane(left, right);
      logo.getStyleClass().add("logo");

      HBox trailing = new HBox(buttons);
      trailing.getStyleClass().add("top-buttons");
      root = WindowFrame.header(logo, search, trailing);
      root.getStyleClass().add("top-bar");
      root.setMinHeight(HEIGHT);
      root.setPrefHeight(HEIGHT);
   }

   @Override
   public Node node() {
      return root;
   }
}
