package com.devlambda.mandorla.ui.view;

import com.devlambda.mandorla.core.command.Command;
import com.devlambda.mandorla.core.command.CommandRegistry;
import com.devlambda.mandorla.core.command.DefaultCommands;
import com.devlambda.mandorla.core.operation.Job;
import com.devlambda.mandorla.core.palette.Palette;
import com.devlambda.mandorla.core.panel.PanelListener.Change;
import com.devlambda.mandorla.core.panel.PanelModel;
import com.devlambda.mandorla.core.panel.Places;
import com.devlambda.mandorla.core.panel.Side;
import com.devlambda.mandorla.core.panel.Workspace;
import com.devlambda.mandorla.core.preview.Previewer;
import com.devlambda.mandorla.core.properties.PropertyReader;
import com.devlambda.mandorla.core.settings.Preferences;
import com.devlambda.mandorla.core.settings.Settings;
import com.devlambda.mandorla.core.stats.Statistics;
import com.devlambda.mandorla.ui.SystemClipboard;
import com.devlambda.mandorla.ui.View;
import com.devlambda.mandorla.ui.WindowFrame;
import com.devlambda.mandorla.ui.icon.IconSet;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Tooltip;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;

import java.time.Clock;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.function.Consumer;

/// The window: `left tree | left panel | centre toolbar | right panel | right tree`, top bar, status bar.
public final class MainView implements View {

   public static final List<List<String>> TOOLBAR = List.of(
         List.of(DefaultCommands.COPY, DefaultCommands.MOVE),
         List.of(DefaultCommands.NEW_FOLDER, DefaultCommands.RENAME, DefaultCommands.DELETE,
               DefaultCommands.UNDO),
         List.of(DefaultCommands.SWAP, DefaultCommands.MIRROR, DefaultCommands.COMPARE, DefaultCommands.MARK_INVERT),
         List.of(DefaultCommands.VIEW, DefaultCommands.PROPERTIES, DefaultCommands.STATISTICS, DefaultCommands.EDIT,
               DefaultCommands.TERMINAL));
   public static final List<String> DIRECTIONAL = List.of(DefaultCommands.COPY, DefaultCommands.MOVE);

   private final Workspace workspace;
   private final CommandRegistry registry;
   private final StackPane root = new StackPane();
   private final Map<Side, PanelView> panels = new EnumMap<>(Side.class);
   private final Map<Side, FolderTree> trees = new EnumMap<>(Side.class);
   private final Map<Side, Statistics> statistics = new EnumMap<>(Side.class);
   private final Map<Side, IcicleView> icicles = new EnumMap<>(Side.class);
   /// Where the tree is, or the icicle in its place.
   private final Map<Side, StackPane> treeSlots = new EnumMap<>(Side.class);
   private final CenterToolbar toolbar;
   private final InlinePrompts prompts;
   private final OppositePane opposite;

   public MainView(Workspace workspace, CommandRegistry registry, IconSet icons, Palette palette,
         Places places, Previewer previewer, PropertyReader properties, Consumer<Job> jobs, InlinePrompts prompts,
         View operations, SettingsView settings, AboutView about, SystemClipboard clipboard, Preferences preferences,
         Clock clock, Executor io, Executor ui) {
      this.workspace = workspace;
      this.registry = registry;
      this.prompts = prompts;
      prompts.setOnClosed(this::focusActive);
      root.getStyleClass().add("main-view");
      String favouriteHint = registry.find(DefaultCommands.FAVOURITE).map(Command::tooltip).orElse("");
      String copyHint = registry.find(DefaultCommands.COPY_FOLDER_PATH).map(Command::tooltip).orElse("");
      opposite = new OppositePane(workspace);
      PreviewView preview = new PreviewView(workspace, registry, opposite, previewer, icons, io, ui);
      PropertiesView sheet = new PropertiesView(workspace, registry, opposite, properties, prompts, jobs, icons, io,
            ui);
      for (Side side : Side.values()) {
         PanelModel panel = workspace.panel(side);
         Node star = new FavouriteStar(panel, places, icons, favouriteHint).node();
         HBox pathEnd = new HBox(new CopyPathButton(side, panel, clipboard, icons, copyHint).node(), star);
         pathEnd.getStyleClass().add("path-end");
         StackPane overlay = new StackPane(opposite.slot(side), prompts.slot(side));
         overlay.setPickOnBounds(false);
         panels.put(side, new PanelView(panel, side, workspace, icons, pathEnd, overlay, this::open));
         trees.put(side, new FolderTree(panel, side, workspace, icons, io, ui));
         panel.addListener(this::panelChanged);
         Statistics counted = new Statistics(panel, io, ui, clock);
         statistics.put(side, counted);
         icicles.put(side, new IcicleView(counted));
         treeSlots.put(side, new StackPane(trees.get(side).node(), icicles.get(side).node()));
         panels.get(side).setOnClearFilter(() -> clearFilter(side));
      }
      StatisticsView charts = new StatisticsView(workspace, registry, opposite, statistics, preferences, icons,
            this::focusActive);
      registry.register(registry.find(DefaultCommands.CLEAR_FILTER).orElseThrow()
            .implemented(w -> w.active().filter().isPresent(), w -> clearFilter(w.activeSide())));
      registry.register(registry.find(DefaultCommands.GO_TO).orElseThrow()
            .implemented(w -> w.active().location() != null, w -> panels.get(w.activeSide()).editPath()));
      toolbar = new CenterToolbar(registry, workspace, icons, TOOLBAR, DIRECTIONAL, this::focusActive);
      preview.openProperty().addListener((o, was, open) -> toolbar.setSelected(DefaultCommands.VIEW, open));
      sheet.openProperty().addListener((o, was, open) -> toolbar.setSelected(DefaultCommands.PROPERTIES, open));
      charts.openProperty().addListener((o, was, open) -> toolbar.setSelected(DefaultCommands.STATISTICS, open));
      charts.openProperty().addListener((o, was, open) -> showIcicles(open));
      statistics.values().forEach(s -> s.addListener(() -> showIcicles(charts.openProperty().get())));
      showIcicles(false);
      Node leftPanel = panels.get(Side.LEFT).node();
      Node rightPanel = panels.get(Side.RIGHT).node();
      HBox.setHgrow(leftPanel, Priority.ALWAYS);
      HBox.setHgrow(rightPanel, Priority.ALWAYS);
      HBox center = new HBox(leftPanel, toolbar.node(), rightPanel);
      center.getStyleClass().add("panels");
      HBox.setHgrow(center, Priority.ALWAYS);
      HBox work = new HBox(treeSlots.get(Side.LEFT), resizeHandle(Side.LEFT), center,
            resizeHandle(Side.RIGHT), treeSlots.get(Side.RIGHT));
      work.getStyleClass().add("work-area");
      PaletteView search = new PaletteView(palette, registry, icons, this::focusActive, toolbar::refresh);
      BorderPane window = new BorderPane();
      window.setTop(new TopBar(about.node(), search.node(), fullScreenButton(icons), connectButton(icons),
            settings.node()).node());
      window.setCenter(work);
      window.setBottom(new StatusBar(registry, operations.node()).node());
      root.getChildren().add(window);
      for (Popover popover : List.of(about.popover(), settings.popover())) {
         root.getChildren().add(popover.layer());
         popover.setReturnFocus(this::focusActive);
         root.addEventFilter(MouseEvent.MOUSE_PRESSED, popover::pressedAnywhere);
      }
      root.getChildren().add(search.results());
      root.getChildren().add(new FileDrag(panels, workspace, registry, icons, this::dropped).layer());
      root.addEventFilter(MouseEvent.MOUSE_PRESSED, search::pressedAnywhere);
      root.addEventFilter(MouseEvent.ANY, this::sideButton);
      workspace.onActiveChanged(this::activeChanged);
   }

   @Override
   public Node node() {
      return root;
   }

   public void install(Scene scene) {
      new KeyRouter(registry, workspace, toolbar::refresh).install(scene);
   }

   public void focusActive() {
      focus(workspace.activeSide());
   }

   private void focus(Side side) {
      if (!prompts.focus(side)) panels.get(side).focus();
   }

   public double treeWidth(Side side) {
      return ((Region) trees.get(side).node()).getPrefWidth();
   }

   public void setTreeWidth(Side side, double width) {
      ((Region) trees.get(side).node()).setPrefWidth(width);
   }

   private void clearFilter(Side side) {
      statistics.get(side).clear();
      focus(side);
   }

   /// The icicle takes the place of the tree while the charts are open and take in subfolders. The tree stays in
   /// the layout, unseen, so that nothing moves.
   private void showIcicles(boolean chartsOpen) {
      for (Side side : Side.values()) {
         boolean icicle = chartsOpen && statistics.get(side).deep();
         Node tree = trees.get(side).node();
         Node shown = icicles.get(side).node();
         if (shown.isVisible() == icicle && tree.isVisible() != icicle) continue;
         shown.setVisible(icicle);
         tree.setVisible(!icicle);
         icicles.get(side).refresh();
      }
   }

   private Node connectButton(IconSet icons) {
      Command command = registry.find(DefaultCommands.CONNECT).orElseThrow();
      Button button = new Button(null, icons.icon("server", 18));
      button.getStyleClass().setAll("connect-button");
      button.setFocusTraversable(false);
      button.setTooltip(new Tooltip(command.tooltip()));
      button.setOnAction(e -> registry.find(DefaultCommands.CONNECT).ifPresent(c -> c.run(workspace)));
      return button;
   }

   private Node fullScreenButton(IconSet icons) {
      Command command = registry.find(DefaultCommands.FULL_SCREEN).orElseThrow();
      Button button = new Button();
      button.getStyleClass().setAll("window-button");
      button.setFocusTraversable(false);
      button.setTooltip(new Tooltip(command.tooltip()));
      button.setOnAction(e -> registry.find(DefaultCommands.FULL_SCREEN).ifPresent(c -> c.run(workspace)));
      WindowFrame.fullScreen(button)
            .subscribe(full -> button.setGraphic(icons.icon(full ? "exitFullScreen" : "fullScreen", 16)));
      return button;
   }

   private Node resizeHandle(Side side) {
      Region tree = (Region) trees.get(side).node();
      return new ResizeHandle(tree, side == Side.LEFT, Settings.DEFAULT_TREE_WIDTH, this::panelSlack).node();
   }

   private double panelSlack() {
      return panels.values().stream()
            .map(p -> (Region) p.node())
            .mapToDouble(r -> r.getWidth() - r.getMinWidth())
            .sum();
   }

   private void dropped() {
      toolbar.refresh();
      focusActive();
   }

   private void open() {
      registry.find(DefaultCommands.OPEN).ifPresent(c -> c.run(workspace));
   }

   /// The back and forward buttons that some mice have. They act on the side under the pointer.
   private void sideButton(MouseEvent event) {
      boolean back = event.getButton() == MouseButton.BACK;
      if (!back && event.getButton() != MouseButton.FORWARD) return;
      // Otherwise whatever is under the pointer may take it for an ordinary click.
      event.consume();
      if (event.getEventType() == MouseEvent.MOUSE_PRESSED && !KeyRouter.keepsKeys(event.getTarget())) {
         activateAt(event.getTarget());
         registry.find(back ? DefaultCommands.BACK : DefaultCommands.FORWARD).ifPresent(c -> c.run(workspace));
      }
   }

   private void activateAt(Object target) {
      for (Node n = target instanceof Node node ? node : null; n != null; n = n.getParent()) {
         for (Side side : Side.values()) {
            if (opposite.contains(n)) {
               // It shows files of the active side, although it lies over the other one.
               return;
            }
            if (n == panels.get(side).node() || n == treeSlots.get(side)) {
               workspace.activate(side);
               return;
            }
         }
      }
   }

   private void panelChanged(PanelModel panel, Change change) {
      if (change != Change.ENTRIES) toolbar.refresh();
   }

   /// Keyboard focus follows the active side, unless it is already on that side (its tree, for instance).
   private void activeChanged(Side side) {
      Node focused = root.getScene() == null ? null : root.getScene().getFocusOwner();
      if (!panels.get(side).contains(focused) && !trees.get(side).contains(focused)) focus(side);
   }
}
