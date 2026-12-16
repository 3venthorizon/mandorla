package com.devlambda.mandorla.ui.view;

import com.devlambda.mandorla.core.command.Command;
import com.devlambda.mandorla.core.command.CommandRegistry;
import com.devlambda.mandorla.core.panel.Side;
import com.devlambda.mandorla.core.panel.Workspace;
import com.devlambda.mandorla.ui.View;
import com.devlambda.mandorla.ui.icon.IconSet;
import javafx.css.PseudoClass;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/// The vertical toolbar between the panels. Directional commands show an arrow toward the inactive panel.
public final class CenterToolbar implements View {

   private static final PseudoClass SELECTED = PseudoClass.getPseudoClass("selected");

   private final CommandRegistry registry;
   private final Workspace workspace;
   private final IconSet icons;
   private final Runnable afterAction;
   private final VBox root = new VBox();
   private final List<StackPane> arrows = new ArrayList<>();
   private final List<Button> buttons = new ArrayList<>();

   /// `groups` lists command ids, a separator between groups. `directional` ids get the tall button with an arrow.
   public CenterToolbar(CommandRegistry registry, Workspace workspace, IconSet icons, List<List<String>> groups,
         List<String> directional, Runnable afterAction) {
      this.registry = registry;
      this.workspace = workspace;
      this.icons = icons;
      this.afterAction = afterAction;
      root.getStyleClass().add("center-toolbar");
      Set<String> tall = Set.copyOf(directional);
      for (int g = 0; g < groups.size(); g++) {
         if (g > 0) {
            Region separator = new Region();
            separator.getStyleClass().add("tool-separator");
            root.getChildren().add(separator);
         }
         groups.get(g).forEach(id -> add(id, tall.contains(id)));
      }
      workspace.onActiveChanged(this::activeChanged);
      activeChanged(workspace.activeSide());
   }

   @Override
   public Node node() {
      return root;
   }

   public void refresh() {
      buttons.forEach(b -> b.setDisable(!((Command) b.getUserData()).isEnabled(workspace)));
   }

   /// Shows whether what this command turns on and off is on.
   public void setSelected(String id, boolean selected) {
      buttons.stream()
            .filter(b -> ((Command) b.getUserData()).id().equals(id))
            .forEach(b -> b.pseudoClassStateChanged(SELECTED, selected));
   }

   private void add(String id, boolean tall) {
      registry.find(id).ifPresent(command -> root.getChildren().add(button(command, tall)));
   }

   private Button button(Command command, boolean tall) {
      Button button = new Button();
      button.getStyleClass().add("tool-button");
      button.setUserData(command);
      button.setFocusTraversable(false);
      Tooltip tooltip = new Tooltip(command.tooltip());
      tooltip.setShowDelay(Duration.millis(300));
      button.setTooltip(tooltip);
      if (tall) {
         StackPane arrow = new StackPane();
         arrows.add(arrow);
         VBox graphic = new VBox(icons.icon(command.icon(), 20), arrow);
         graphic.getStyleClass().add("tool-stack");
         button.setGraphic(graphic);
         button.getStyleClass().add("tall");
      } else {
         button.setGraphic(icons.icon(command.icon(), 20));
      }
      button.setOnAction(e -> run(command));
      button.setDisable(!command.isEnabled(workspace));
      buttons.add(button);
      return button;
   }

   private void run(Command command) {
      command.run(workspace);
      afterAction.run();
   }

   private void activeChanged(Side active) {
      String direction = active == Side.LEFT ? "arrowRight" : "arrowLeft";
      arrows.forEach(a -> a.getChildren().setAll(icons.icon(direction, 16)));
      refresh();
   }
}
