package com.devlambda.mandorla.ui.view;

import com.devlambda.mandorla.ui.View;
import com.devlambda.mandorla.ui.WindowFrame;
import javafx.scene.Node;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;

/// The logo, the search box and the buttons for servers and settings; also the title bar of the window.
public final class TopBar implements View {

   public static final double HEIGHT = 48;

   private final Region root;

   public TopBar(Node logo, Node search, Node... buttons) {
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
