package com.devlambda.mandorla.ui.view;

import com.devlambda.mandorla.ui.View;
import com.devlambda.mandorla.ui.WindowFrame;
import javafx.scene.Node;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;

/// The logo, the search box and the buttons for servers and settings; also the title bar of the window.
/// `windowButton` goes beside the window's own buttons, and looks like them.
public final class TopBar implements View {

   public static final double HEIGHT = 48;

   private final Region root;

   public TopBar(Node logo, Node search, Node windowButton, Node... buttons) {
      HBox appButtons = new HBox(buttons);
      appButtons.getStyleClass().add("top-buttons");
      HBox trailing = new HBox(appButtons, windowButton);
      trailing.getStyleClass().add("top-trailing");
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
