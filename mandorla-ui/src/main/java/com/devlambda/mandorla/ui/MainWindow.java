package com.devlambda.mandorla.ui;

import com.devlambda.mandorla.core.command.Command;
import com.devlambda.mandorla.core.command.CommandRegistry;
import com.devlambda.mandorla.core.panel.Workspace;
import com.devlambda.mandorla.core.panel.Workspace.Side;

import javafx.scene.control.SplitPane;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.VBox;

/**
 * The main window content: the two panels side by side, with the running operations and the F-key bar below.
 */
public final class MainWindow extends BorderPane {

   private final Workspace workspace;
   private final PanelView leftView;
   private final PanelView rightView;
   private final OperationsDock dock = new OperationsDock();

   public MainWindow(Workspace workspace, CommandRegistry registry) {
      this.workspace = workspace;
      Runnable open = () -> registry.find("panel.open").ifPresent(Command::run);
      this.leftView = new PanelView(workspace, Side.LEFT, open);
      this.rightView = new PanelView(workspace, Side.RIGHT, open);

      SplitPane panels = new SplitPane(leftView, rightView);
      panels.setDividerPositions(0.5);
      setCenter(panels);
      setBottom(new VBox(dock, new KeyBar(registry, this::focusActivePanel)));
      registerCommands(registry);
   }

   public OperationsDock dock() {
      return dock;
   }

   public void focusActivePanel() {
      view(workspace.activeSide()).focusTable();
   }

   private PanelView view(Side side) {
      return side == Side.LEFT ? leftView : rightView;
   }

   private void registerCommands(CommandRegistry registry) {
      registry.register(Command.of("panel.focus-path", "Edit path", () -> view(workspace.activeSide()).focusPathField(),
            "Mod+L"));
      registry.register(Command.of("panel.roots.left", "Drives (left panel)", () -> view(Side.LEFT).showRoots(),
            "Alt+F1"));
      registry.register(Command.of("panel.roots.right", "Drives (right panel)", () -> view(Side.RIGHT).showRoots(),
            "Alt+F2"));
   }
}
