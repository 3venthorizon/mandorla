package com.devlambda.mandorla.ui.view;

import com.devlambda.mandorla.core.command.Command;
import com.devlambda.mandorla.core.command.CommandRegistry;
import com.devlambda.mandorla.core.command.DefaultCommands;
import com.devlambda.mandorla.ui.View;
import com.devlambda.mandorla.ui.icon.IconSet;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.shape.Circle;

/// Logo, the command palette box and the settings button.
public final class TopBar implements View {

   private final HBox root = new HBox();

   public TopBar(CommandRegistry registry, IconSet icons) {
      root.getStyleClass().add("top-bar");
      Circle left = new Circle(10, 10, 9);
      Circle right = new Circle(19, 10, 9);
      left.getStyleClass().add("logo-ring");
      right.getStyleClass().add("logo-ring");
      Pane logo = new Pane(left, right);
      logo.getStyleClass().add("logo");

      String keys = registry.find(DefaultCommands.PALETTE).map(Command::keys)
            .filter(k -> !k.isEmpty()).map(k -> k.getFirst().display()).orElse("");
      Label prompt = new Label("Search files or run a command");
      prompt.getStyleClass().add("prompt");
      Region gap = new Region();
      HBox.setHgrow(gap, Priority.ALWAYS);
      Label shortcut = new Label(keys);
      shortcut.getStyleClass().add("shortcut");
      HBox palette = new HBox(icons.icon("search", 16), prompt, gap, shortcut);
      palette.getStyleClass().add("palette");

      Region before = new Region();
      Region after = new Region();
      HBox.setHgrow(before, Priority.ALWAYS);
      HBox.setHgrow(after, Priority.ALWAYS);
      root.getChildren().addAll(logo, before, palette, after, icons.icon("sliders", 18));
   }

   @Override
   public Node node() {
      return root;
   }
}
