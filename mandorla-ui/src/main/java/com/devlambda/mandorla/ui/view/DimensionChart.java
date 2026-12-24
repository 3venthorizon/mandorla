package com.devlambda.mandorla.ui.view;

import com.devlambda.mandorla.core.fs.FileEntry;
import com.devlambda.mandorla.core.stats.Dimension;
import com.devlambda.mandorla.core.stats.Dimension.Tick;
import com.devlambda.mandorla.core.stats.Statistics;
import com.devlambda.mandorla.ui.icon.IconSet;
import javafx.css.PseudoClass;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.OverrunStyle;
import javafx.scene.control.Tooltip;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Circle;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/// One dimension of the statistics: its histogram, the ranges chosen on it, and the entry at the panel's cursor.
/// Drag to choose a range, drag a range to move it and its ends to resize it; Shift adds a range; a click beside the
/// ranges clears them. On points, such as types, a click picks or drops one, and a drag works as on a scale.
final class DimensionChart {

   private static final PseudoClass OUTSIDE = PseudoClass.getPseudoClass("outside");
   private static final PseudoClass PICKED = PseudoClass.getPseudoClass("picked");
   /// The place for entries without a value, at the start of a scale.
   private static final double SLOT = 40;
   private static final double GAP = 2;
   private static final double BELOW = 18;
   private static final double GRAB = 5;
   private static final double HANDLE_HEIGHT = 16;

   private final Statistics statistics;
   private final VBox root = new VBox();
   private final Label grip = new Label("⋮⋮");
   private final Label title = new Label();
   private final Label count = new Label();
   private final Label range = new Label();
   private final Button clear = new Button();
   private final Plot plot = new Plot();
   private Dimension dimension;
   private int[] counts = new int[0];
   private Set<Integer> picks = Set.of();
   private int cursor = -1;

   private Gesture gesture;
   private int anchor;
   private int pressedAt;
   private boolean moved;
   private Run grabbed;
   private Set<Integer> kept;

   DimensionChart(Statistics statistics, IconSet icons) {
      this.statistics = statistics;
      grip.getStyleClass().add("stat-grip");
      grip.setCursor(Cursor.MOVE);
      title.getStyleClass().add("stat-title");
      count.getStyleClass().add("stat-count");
      range.getStyleClass().add("stat-range");
      range.setMinWidth(0);
      range.setTextOverrun(OverrunStyle.ELLIPSIS);
      Region space = new Region();
      HBox.setHgrow(space, Priority.ALWAYS);
      clear.setGraphic(icons.icon("close", 10));
      clear.getStyleClass().add("stat-clear");
      clear.setFocusTraversable(false);
      clear.setTooltip(new Tooltip("Clear"));
      clear.setOnAction(e -> statistics.setPicks(dimension, Set.of()));
      HBox head = new HBox(grip, title, count, space, range, clear);
      head.getStyleClass().add("stat-head");
      head.setAlignment(Pos.CENTER_LEFT);
      VBox.setVgrow(plot, Priority.ALWAYS);
      root.getStyleClass().add("stat-chart");
      root.setMinHeight(0);
      root.getChildren().addAll(head, plot);
      plot.setOnMousePressed(this::pressed);
      plot.setOnMouseDragged(this::dragged);
      plot.setOnMouseReleased(this::released);
      plot.setOnMouseMoved(this::hovered);
   }

   Node node() {
      return root;
   }

   Node grip() {
      return grip;
   }

   String id() {
      return dimension.id();
   }

   void update(Dimension next, Optional<FileEntry> atCursor) {
      int[] nextCounts = statistics.counts(next);
      Set<Integer> nextPicks = statistics.picks(next);
      int nextCursor = atCursor.map(next::column).orElse(-1);
      boolean repicked = !nextPicks.equals(picks);
      // Told of every change, such as each step of a walk, but most leave the chart as it is.
      if (next == dimension && nextCounts == counts && nextCursor == cursor && !repicked) return;
      boolean rebuilt = dimension == null || !dimension.ticks().equals(next.ticks())
            || dimension.columns() != next.columns();
      dimension = next;
      counts = nextCounts;
      picks = nextPicks;
      cursor = nextCursor;
      title.setText(next.label());
      int counted;
      if (picks.isEmpty()) {
         counted = Arrays.stream(counts)
               .sum();
      } else {
         counted = picks.stream()
               .filter(c -> c < counts.length)
               .mapToInt(c -> counts[c])
               .sum();
      }
      count.setText(String.format(Locale.ENGLISH, "%,d", counted));
      range.setText(picks.isEmpty() ? "" : next.describe(picks));
      clear.setVisible(!picks.isEmpty());
      if (rebuilt) plot.build();
      if (rebuilt || repicked) plot.mark();
      plot.requestLayout();
   }

   private void pressed(MouseEvent event) {
      if (event.getButton() != MouseButton.PRIMARY || dimension == null) return;
      int column = plot.columnAt(event.getX());
      pressedAt = column;
      moved = false;
      grabbed = null;
      Set<Integer> before = new HashSet<>(picks);
      for (Run run : runs(picks)) {
         boolean start = Math.abs(event.getX() - plot.left(run.from)) <= GRAB;
         boolean end = Math.abs(event.getX() - plot.right(run.to)) <= GRAB;
         if (start || end) {
            gesture = Gesture.RESIZE;
            anchor = start ? run.to : run.from;
            kept = without(before, run);
            return;
         }
         if (column >= run.from && column <= run.to) {
            gesture = Gesture.MOVE;
            grabbed = run;
            kept = without(before, run);
            return;
         }
      }
      gesture = Gesture.NEW;
      anchor = column;
      kept = event.isShiftDown() ? before : new HashSet<>();
   }

   private void dragged(MouseEvent event) {
      if (gesture == null) return;
      int column = plot.columnAt(event.getX());
      if (column != pressedAt) moved = true;
      if (moved) statistics.setPicks(dimension, dragging(column), false);
   }

   private Set<Integer> dragging(int column) {
      Set<Integer> next = new HashSet<>(kept);
      if (gesture == Gesture.MOVE) {
         int first = dimension.points() ? 0 : 1;
         int width = grabbed.to - grabbed.from;
         int from = Math.clamp(grabbed.from + column - pressedAt, first, dimension.columns() - 1 - width);
         for (int c = from; c <= from + width; c++) {
            next.add(c);
         }
         return next;
      }
      for (int c = Math.min(anchor, column); c <= Math.max(anchor, column); c++) {
         next.add(c);
      }
      return next;
   }

   private void released(MouseEvent event) {
      if (gesture == null) return;
      Gesture was = gesture;
      gesture = null;
      if (moved) {
         statistics.setPicks(dimension, picks, true);
         return;
      }
      Set<Integer> next = new HashSet<>(picks);
      if (dimension.points() || event.isShiftDown()) {
         if (!next.remove(pressedAt)) next.add(pressedAt);
      } else if (was == Gesture.NEW) {
         // A click beside the ranges clears them; where there are none, it picks the column.
         next = picks.isEmpty() ? Set.of(pressedAt) : Set.of();
      } else {
         return;
      }
      statistics.setPicks(dimension, next);
   }

   private void hovered(MouseEvent event) {
      boolean edge = false;
      if (dimension != null) {
         for (Run run : runs(picks)) {
            edge |= Math.abs(event.getX() - plot.left(run.from)) <= GRAB
                  || Math.abs(event.getX() - plot.right(run.to)) <= GRAB;
         }
      }
      plot.setCursor(edge ? Cursor.H_RESIZE : Cursor.DEFAULT);
   }

   private static Set<Integer> without(Set<Integer> picked, Run run) {
      Set<Integer> rest = new HashSet<>(picked);
      for (int c = run.from; c <= run.to; c++) {
         rest.remove(c);
      }
      return rest;
   }

   /// The picked columns as runs of neighbours.
   private static List<Run> runs(Set<Integer> picked) {
      List<Run> runs = new ArrayList<>();
      List<Integer> sorted = picked.stream()
            .sorted()
            .toList();
      int from = -1;
      int last = -2;
      for (int column : sorted) {
         if (column != last + 1) {
            if (from >= 0) runs.add(new Run(from, last));
            from = column;
         }
         last = column;
      }
      if (from >= 0) runs.add(new Run(from, last));
      return runs;
   }

   private enum Gesture { NEW, MOVE, RESIZE }

   private record Run(int from, int to) {
   }

   /// The histogram, its axis and ticks, drawn to fit whatever room it gets.
   private final class Plot extends Region {

      private final List<Region> columns = new ArrayList<>();
      private final List<Region> tickMarks = new ArrayList<>();
      private final List<Label> tickLabels = new ArrayList<>();
      private final List<Region> brushes = new ArrayList<>();
      private final List<Region> handles = new ArrayList<>();
      private final Region axis = new Region();
      private final Circle dot = new Circle(4);

      Plot() {
         getStyleClass().add("stat-plot");
         setMinHeight(0);
         axis.getStyleClass().add("stat-axis");
         dot.getStyleClass().add("stat-dot");
         dot.setMouseTransparent(true);
      }

      void build() {
         columns.clear();
         tickMarks.clear();
         tickLabels.clear();
         for (int i = 0; i < dimension.columns(); i++) {
            Region column = new Region();
            column.getStyleClass().add("stat-column");
            column.setMouseTransparent(true);
            columns.add(column);
         }
         for (Tick tick : dimension.ticks()) {
            Region mark = new Region();
            mark.getStyleClass().add("stat-tick-mark");
            tickMarks.add(mark);
            Label label = new Label(tick.label());
            label.getStyleClass().add("stat-tick");
            label.setMinWidth(0);
            label.setTextOverrun(OverrunStyle.CLIP);
            if (dimension.points()) label.setAlignment(Pos.CENTER);
            tickLabels.add(label);
         }
         placeChildren();
      }

      /// Colours the columns and ticks for the picks, and sets the ranges over them.
      void mark() {
         for (int i = 0; i < columns.size(); i++) {
            columns.get(i).pseudoClassStateChanged(OUTSIDE, !picks.isEmpty() && !picks.contains(i));
         }
         if (dimension.points()) {
            for (int i = 0; i < tickLabels.size(); i++) {
               tickLabels.get(i).pseudoClassStateChanged(PICKED, picks.contains(i));
            }
         }
         brushes.clear();
         handles.clear();
         for (Run _ : runs(picks)) {
            Region brush = new Region();
            brush.getStyleClass().add("stat-brush");
            brush.setMouseTransparent(true);
            brushes.add(brush);
            for (int end = 0; end < 2; end++) {
               Region handle = new Region();
               handle.getStyleClass().add("stat-handle");
               handle.setMouseTransparent(true);
               handles.add(handle);
            }
         }
         placeChildren();
      }

      private void placeChildren() {
         getChildren().setAll(brushes);
         getChildren().addAll(columns);
         getChildren().add(axis);
         getChildren().addAll(tickMarks);
         getChildren().addAll(tickLabels);
         getChildren().addAll(handles);
         getChildren().add(dot);
      }

      /// Nothing but its share of the room: else the size it was laid out at would stick.
      @Override
      protected double computePrefHeight(double width) {
         return 0;
      }

      @Override
      protected double computePrefWidth(double height) {
         return 0;
      }

      @Override
      protected void layoutChildren() {
         if (dimension == null) return;
         double width = getWidth();
         double axisY = Math.max(4, getHeight() - BELOW);
         double top = 4;
         int highest = Arrays.stream(counts)
               .max()
               .orElse(0);
         for (int i = 0; i < columns.size(); i++) {
            int counted = i < counts.length ? counts[i] : 0;
            double height = highest == 0 || counted == 0 ? 0 : Math.max(2, (axisY - top) * counted / highest);
            columns.get(i).resizeRelocate(left(i), axisY - height, right(i) - left(i), height);
         }
         axis.resizeRelocate(0, axisY, width, 1);
         List<Tick> ticks = dimension.ticks();
         for (int i = 0; i < ticks.size(); i++) {
            double x = xAt(ticks.get(i).at());
            tickMarks.get(i).resizeRelocate(Math.round(x), axisY, 1, 4);
            Label label = tickLabels.get(i);
            double labelWidth;
            if (dimension.points()) labelWidth = width / dimension.columns();
            else labelWidth = Math.min(width, label.prefWidth(-1));
            double labelX = Math.clamp(x - labelWidth / 2, 0, Math.max(0, width - labelWidth));
            label.resizeRelocate(labelX, axisY + 3, labelWidth, label.prefHeight(labelWidth));
         }
         List<Run> runs = runs(picks);
         for (int i = 0; i < brushes.size() && i < runs.size(); i++) {
            double from = left(runs.get(i).from) - 1;
            double to = right(runs.get(i).to) + 1;
            brushes.get(i).resizeRelocate(from, top - 2, to - from, axisY - top + 2);
            double handleY = top + (axisY - top - HANDLE_HEIGHT) / 2;
            handles.get(2 * i).resizeRelocate(from - 2, handleY, 4, HANDLE_HEIGHT);
            handles.get(2 * i + 1).resizeRelocate(to - 2, handleY, 4, HANDLE_HEIGHT);
         }
         dot.setVisible(cursor >= 0);
         if (cursor >= 0) {
            dot.setCenterX((left(cursor) + right(cursor)) / 2);
            dot.setCenterY(axisY);
         }
      }

      /// Columns on a scale share the room after the slot; points share all of it.
      private double step() {
         if (dimension.points()) return getWidth() / dimension.columns();
         return (getWidth() - SLOT) / (dimension.columns() - 1);
      }

      double left(int column) {
         if (dimension.points()) return column * step() + GAP / 2;
         return column == 0 ? 0 : SLOT + (column - 1) * step() + GAP / 2;
      }

      double right(int column) {
         if (dimension.points()) return (column + 1) * step() - GAP / 2;
         return column == 0 ? SLOT - 2 * GAP - 4 : SLOT + column * step() - GAP / 2;
      }

      private double xAt(double at) {
         if (dimension.points()) return at * step();
         return at < 1 ? at * (SLOT - 2 * GAP - 4) : SLOT + (at - 1) * step();
      }

      int columnAt(double x) {
         int column = 0;
         if (dimension.points()) column = (int) Math.floor(x / step());
         else if (x >= SLOT) column = 1 + (int) Math.floor((x - SLOT) / step());
         return Math.clamp(column, 0, dimension.columns() - 1);
      }
   }
}
