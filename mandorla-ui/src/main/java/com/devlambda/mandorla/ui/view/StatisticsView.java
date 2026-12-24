package com.devlambda.mandorla.ui.view;

import com.devlambda.mandorla.core.command.CommandRegistry;
import com.devlambda.mandorla.core.command.DefaultCommands;
import com.devlambda.mandorla.core.fs.FileEntry;
import com.devlambda.mandorla.core.panel.Side;
import com.devlambda.mandorla.core.panel.Workspace;
import com.devlambda.mandorla.core.settings.Preferences;
import com.devlambda.mandorla.core.stats.Dimension;
import com.devlambda.mandorla.core.stats.Measures;
import com.devlambda.mandorla.core.stats.Statistics;
import com.devlambda.mandorla.core.stats.Survey;
import com.devlambda.mandorla.core.stats.Survey.Progress;
import com.devlambda.mandorla.ui.icon.IconSet;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Circle;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/// The statistics of the active panel's folder, over the other panel: the boxes and one chart per dimension, which
/// together filter the panel.
public final class StatisticsView implements OppositePane.Sheet {

   private final Workspace workspace;
   private final OppositePane pane;
   private final Map<Side, Statistics> statistics;
   private final Preferences preferences;
   private final IconSet icons;
   private final Runnable returnFocus;
   private final VBox root = new VBox();
   private final Label name = new Label();
   private final Label details = new Label();
   private final ToggleButton subfolders = new ToggleButton();
   private final Button stop = new Button("Stop");
   private final TextField nameBox = new TextField();
   private final TextField extensionsBox = new TextField();
   private final VBox charts = new VBox();
   private final Map<Side, Map<String, DimensionChart>> chartsBySide = new HashMap<>();
   private final ReadOnlyBooleanWrapper open = new ReadOnlyBooleanWrapper();
   private final BooleanProperty stopShown = new SimpleBooleanProperty();
   private Statistics shown;
   private boolean syncing;
   private DimensionChart moving;
   private double movingFrom;

   StatisticsView(Workspace workspace, CommandRegistry registry, OppositePane pane, Map<Side, Statistics> statistics,
         Preferences preferences, IconSet icons, Runnable returnFocus) {
      this.workspace = workspace;
      this.pane = pane;
      this.statistics = statistics;
      this.preferences = preferences;
      this.icons = icons;
      this.returnFocus = returnFocus;
      registry.register(registry.find(DefaultCommands.STATISTICS).orElseThrow()
            .implemented(w -> w.active().location() != null, w -> toggle()));
      for (Statistics each : statistics.values()) {
         each.addListener(() -> changed(each));
         each.setOrder(preferences.charts());
      }
      preferences.onChanged(() -> statistics.values().forEach(s -> s.setOrder(preferences.charts())));
      workspace.onActiveChanged(s -> follow());

      StackPane symbol = new StackPane(icons.icon("chart", 18));
      name.getStyleClass().add("stat-name");
      name.setMinWidth(0);
      details.getStyleClass().add("preview-details");
      details.setMinWidth(0);
      HBox.setHgrow(details, Priority.ALWAYS);
      details.setMaxWidth(Double.MAX_VALUE);
      // The switch of the settings card.
      subfolders.getStyleClass().setAll("settings-switch", "stat-switch");
      subfolders.setGraphic(new Circle(8));
      subfolders.setFocusTraversable(false);
      subfolders.setTooltip(new Tooltip("Take in everything below the folder"));
      subfolders.setOnAction(e -> subfolders());
      Label subfoldersLabel = new Label("Subfolders");
      subfoldersLabel.getStyleClass().add("stat-switch-label");
      subfoldersLabel.setMinWidth(Label.USE_PREF_SIZE);
      subfoldersLabel.setOnMouseClicked(e -> subfolders.fire());
      stop.getStyleClass().add("stat-stop");
      stop.setFocusTraversable(false);
      stop.setMinWidth(Button.USE_PREF_SIZE);
      stop.setTooltip(new Tooltip("Stop counting and keep what was found"));
      stop.setOnAction(e -> stopCounting());
      PanelView.showWhen(stop, stopShown);
      Button close = new Button();
      close.setGraphic(icons.icon("close", 14));
      close.getStyleClass().add("preview-close");
      close.setFocusTraversable(false);
      close.setTooltip(new Tooltip("Close"));
      close.setOnAction(e -> pane.toggle(this));
      HBox header = new HBox(symbol, name, details, stop, subfoldersLabel, subfolders, close);
      header.getStyleClass().add("preview-header");

      box(nameBox, "Name", "Names that hold this, in any case; * and ? match any text and any letter");
      box(extensionsBox, "Extensions, as jpg png", "Files with any of these extensions");
      HBox.setHgrow(extensionsBox, Priority.ALWAYS);
      nameBox.textProperty().addListener((o, was, now) -> typed());
      extensionsBox.textProperty().addListener((o, was, now) -> typed());
      HBox boxes = new HBox(nameBox, extensionsBox);
      boxes.getStyleClass().add("stat-boxes");

      charts.getStyleClass().add("stat-charts");
      charts.setMinHeight(0);
      VBox.setVgrow(charts, Priority.ALWAYS);
      root.getStyleClass().addAll("properties", "statistics");
      root.setMinSize(0, 0);
      root.getChildren().addAll(header, boxes, charts);
   }

   ReadOnlyBooleanProperty openProperty() {
      return open.getReadOnlyProperty();
   }

   @Override
   public Node node() {
      return root;
   }

   @Override
   public void setOpen(boolean next) {
      open.set(next);
      if (!next && shown != null) {
         shown.setShown(false);
         shown = null;
      }
   }

   @Override
   public void placed() {
      follow();
   }

   /// Opens the sheet with the cursor in the name box, or closes it.
   private void toggle() {
      boolean opening = !open.get();
      pane.toggle(this);
      if (opening) nameBox.requestFocus();
   }

   private void follow() {
      if (!open.get()) return;
      Statistics next = statistics.get(workspace.activeSide());
      if (next == shown) return;
      if (shown != null) shown.setShown(false);
      shown = next;
      next.setShown(true);
      changed(next);
   }

   private void box(TextField box, String prompt, String tip) {
      box.setPromptText(prompt);
      box.getStyleClass().addAll("path-field", "stat-box");
      box.setTooltip(new Tooltip(tip));
      box.addEventFilter(KeyEvent.KEY_PRESSED, e -> boxKey(box, e));
   }

   private void boxKey(TextField box, KeyEvent event) {
      KeyCode code = event.getCode();
      if (code == KeyCode.ENTER || code == KeyCode.DOWN) {
         event.consume();
         returnFocus.run();
      } else if (code == KeyCode.ESCAPE) {
         event.consume();
         if (box.getText().isEmpty()) returnFocus.run();
         else box.clear();
      }
   }

   private void typed() {
      if (syncing || shown == null) return;
      shown.setName(nameBox.getText());
      shown.setExtensions(extensionsBox.getText());
   }

   private void subfolders() {
      if (shown != null) shown.setDeep(subfolders.isSelected());
   }

   private void stopCounting() {
      if (shown != null) shown.stop();
   }

   private void changed(Statistics source) {
      if (source != shown) return;
      Path folder = source.panel().location();
      if (folder == null) name.setText("");
      else name.setText(folder.getFileName() == null ? folder.toString() : folder.getFileName().toString());
      details.setText(details(source));
      subfolders.setSelected(source.deep());
      stopShown.set(source.surveying());
      syncing = true;
      if (!nameBox.getText().equals(source.name())) nameBox.setText(source.name());
      if (!extensionsBox.getText().equals(source.extensions())) extensionsBox.setText(source.extensions());
      syncing = false;
      Side side = workspace.activeSide();
      Map<String, DimensionChart> bySide = chartsBySide.computeIfAbsent(side, s -> new HashMap<>());
      Optional<FileEntry> atCursor = source.panel().cursorEntry();
      List<Node> nodes = new ArrayList<>();
      for (Dimension dimension : source.dimensions()) {
         DimensionChart chart = bySide.computeIfAbsent(dimension.id(), id -> chart(source));
         chart.update(dimension, atCursor);
         VBox.setVgrow(chart.node(), Priority.ALWAYS);
         nodes.add(chart.node());
      }
      if (!charts.getChildren().equals(nodes)) charts.getChildren().setAll(nodes);
   }

   private static String details(Statistics source) {
      Optional<Progress> progress = source.progress();
      if (source.counting()) {
         int found = progress.map(Progress::count).orElse(source.total());
         return "counting  ·  " + String.format(Locale.ENGLISH, "%,d", found) + "…";
      }
      StringBuilder text = new StringBuilder(Measures.count(source.total(), "item"));
      text.append("  ·  ").append(Measures.size(source.totalBytes()));
      progress.filter(p -> p.unreadable() > 0).ifPresent(p -> text.append("  ·  ")
            .append(Measures.count(p.unreadable(), "folder")).append(" not readable"));
      if (progress.filter(Progress::capped).isPresent()) {
         text.append("  ·  stopped at ").append(String.format(Locale.ENGLISH, "%,d", Survey.CAP));
      }
      return text.toString();
   }

   private DimensionChart chart(Statistics source) {
      DimensionChart chart = new DimensionChart(source, icons);
      chart.grip().addEventHandler(MouseEvent.MOUSE_PRESSED, e -> grabbed(chart, e));
      chart.grip().addEventHandler(MouseEvent.MOUSE_DRAGGED, e -> moved(chart, e));
      chart.grip().addEventHandler(MouseEvent.MOUSE_RELEASED, e -> dropped(chart, e));
      return chart;
   }

   private void grabbed(DimensionChart chart, MouseEvent event) {
      moving = chart;
      movingFrom = event.getSceneY();
      chart.node().getStyleClass().add("moving");
   }

   private void moved(DimensionChart chart, MouseEvent event) {
      if (moving == chart) chart.node().setTranslateY(event.getSceneY() - movingFrom);
   }

   /// Puts the chart where it was let go, between the others, and remembers the order.
   private void dropped(DimensionChart chart, MouseEvent event) {
      if (moving != chart) return;
      moving = null;
      chart.node().setTranslateY(0);
      chart.node().getStyleClass().remove("moving");
      double y = charts.sceneToLocal(0, event.getSceneY()).getY();
      List<String> order = new ArrayList<>();
      int place = 0;
      for (Node node : charts.getChildren()) {
         if (node == chart.node()) continue;
         if (node.getBoundsInParent().getMinY() + node.getBoundsInParent().getHeight() / 2 < y) place++;
      }
      Map<String, DimensionChart> bySide = chartsBySide.get(workspace.activeSide());
      for (Node node : charts.getChildren()) {
         if (node == chart.node()) continue;
         bySide.values().stream()
               .filter(c -> c.node() == node)
               .findFirst()
               .ifPresent(c -> order.add(c.id()));
      }
      order.add(Math.min(place, order.size()), chart.id());
      List<String> full = new ArrayList<>(order);
      preferences.charts().stream()
            .filter(id -> !full.contains(id))
            .forEach(full::add);
      Statistics.ORDER.stream()
            .filter(id -> !full.contains(id))
            .forEach(full::add);
      preferences.setCharts(full);
   }
}
