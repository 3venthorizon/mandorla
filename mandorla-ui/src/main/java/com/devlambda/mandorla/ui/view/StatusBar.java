package com.devlambda.mandorla.ui.view;

import com.devlambda.mandorla.core.command.Command;
import com.devlambda.mandorla.core.command.CommandRegistry;
import com.devlambda.mandorla.ui.View;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.util.Duration;

import java.util.stream.Collectors;

/// Running operations on the left, the shortcut list behind `?` on the right.
public final class StatusBar implements View {

   private final HBox root = new HBox();

   public StatusBar(CommandRegistry registry, Node operations) {
      root.getStyleClass().add("status-bar");
      Region gap = new Region();
      HBox.setHgrow(gap, Priority.ALWAYS);
      Label keys = new Label("?");
      keys.getStyleClass().add("keys-hint");
      Tooltip tooltip = new Tooltip(shortcuts(registry));
      tooltip.getStyleClass().add("shortcuts");
      tooltip.setShowDelay(Duration.millis(150));
      tooltip.setShowDuration(Duration.INDEFINITE);
      keys.setTooltip(tooltip);
      root.getChildren().addAll(operations, gap, keys);
   }

   @Override
   public Node node() {
      return root;
   }

   private static String shortcuts(CommandRegistry registry) {
      return registry.all().stream()
            .filter(c -> !c.keys().isEmpty())
            .map(StatusBar::line)
            .collect(Collectors.joining("\n"));
   }

   private static String line(Command command) {
      String keys = command.keys().stream()
            .map(k -> k.display())
            .collect(Collectors.joining(" / "));
      return String.format("%-28s %s", command.label(), keys);
   }
}
