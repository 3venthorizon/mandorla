package com.devlambda.mandorla.ui.view;

import com.devlambda.mandorla.core.command.CommandRegistry;
import com.devlambda.mandorla.core.command.DefaultCommands;
import com.devlambda.mandorla.core.fs.FileEntry;
import com.devlambda.mandorla.core.panel.PanelModel;
import com.devlambda.mandorla.core.panel.Side;
import com.devlambda.mandorla.core.panel.Workspace;
import com.devlambda.mandorla.ui.icon.IconSet;
import javafx.event.EventHandler;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.stage.Window;

import java.util.List;
import java.util.Map;

/// Dragging rows: the left button copies to the other panel, the right button moves, and the red strip at the
/// bottom of the source panel deletes. Each runs its command, so what it may do and what it asks stay the same.
/// It lives inside the window: files cannot be dragged to or from other programs.
final class FileDrag implements RowDrags {

   /// How far the pointer moves before a press becomes a drag, so that a shaky click stays a click.
   private static final double THRESHOLD = 6;
   private static final double GHOST_OFFSET = 14;

   private enum Target { NONE, PANEL, DELETE }

   private final Map<Side, PanelView> panels;
   private final Workspace workspace;
   private final CommandRegistry registry;
   private final IconSet icons;
   private final Runnable afterDrop;
   private final Pane layer = new Pane();
   private final Label ghostText = new Label();
   private final HBox ghost = new HBox(ghostText);
   private final EventHandler<KeyEvent> escape = this::escape;

   private Side source;
   private MouseButton button;
   /// Out of an archive, the right button copies too: nothing in it can be moved.
   private boolean copies;
   private Point2D start;
   private List<FileEntry> carried = List.of();
   private boolean begun;
   private boolean dragging;
   private Target target = Target.NONE;
   private Window window;

   /// `afterDrop` runs after a command was started by a drop, as after a key.
   FileDrag(Map<Side, PanelView> panels, Workspace workspace, CommandRegistry registry, IconSet icons,
         Runnable afterDrop) {
      this.panels = panels;
      this.workspace = workspace;
      this.registry = registry;
      this.icons = icons;
      this.afterDrop = afterDrop;
      layer.setMouseTransparent(true);
      layer.setPickOnBounds(false);
      layer.getStyleClass().add("drag-layer");
      ghost.getStyleClass().add("drag-ghost");
      ghost.setManaged(false);
      ghost.setVisible(false);
      layer.getChildren().add(ghost);
      panels.values().forEach(p -> p.setDrags(this));
   }

   /// Lies over the whole window, for the label that follows the pointer.
   Node layer() {
      return layer;
   }

   @Override
   public void pressed(Side side, FileEntry entry, MouseEvent event) {
      PanelModel panel = workspace.panel(side);
      source = side;
      button = event.getButton();
      copies = button == MouseButton.PRIMARY || panel.readOnly();
      start = new Point2D(event.getSceneX(), event.getSceneY());
      carried = panel.isMarked(entry) ? panel.markedEntries() : List.of(entry);
      begun = false;
      dragging = false;
   }

   @Override
   public void dragged(MouseEvent event) {
      if (source == null || !held(event)) return;
      if (!dragging && (begun || start.distance(event.getSceneX(), event.getSceneY()) < THRESHOLD)) return;
      event.consume();
      if (!dragging) begin(event);
      follow(event.getSceneX(), event.getSceneY());
   }

   @Override
   public boolean released(MouseEvent event) {
      if (source == null || event.getButton() != button) return false;
      boolean wasDragged = begun;
      if (dragging) {
         event.consume();
         follow(event.getSceneX(), event.getSceneY());
         Target dropped = target;
         Side from = source;
         end();
         drop(from, dropped);
      }
      source = null;
      return wasDragged;
   }

   private boolean held(MouseEvent event) {
      return button == MouseButton.PRIMARY ? event.isPrimaryButtonDown() : event.isSecondaryButtonDown();
   }

   private void begin(MouseEvent event) {
      begun = true;
      dragging = true;
      target = null;
      panels.get(source).showDeleteZone(!workspace.panel(source).readOnly());
      ghost.setVisible(true);
      window = event.getSource() instanceof Node node && node.getScene() != null ? node.getScene().getWindow() : null;
      // On the window, so that Esc is seen before the keys of the scene, where it unmarks.
      if (window != null) window.addEventFilter(KeyEvent.KEY_PRESSED, escape);
   }

   private void follow(double sceneX, double sceneY) {
      Target now = targetAt(sceneX, sceneY);
      if (now != target) {
         target = now;
         panels.get(source.opposite()).setDropTarget(now == Target.PANEL);
         panels.get(source).setDeleteArmed(now == Target.DELETE);
         describe();
      }
      Point2D at = layer.sceneToLocal(sceneX, sceneY);
      ghost.autosize();
      ghost.relocate(at.getX() + GHOST_OFFSET, at.getY() + GHOST_OFFSET);
   }

   private Target targetAt(double sceneX, double sceneY) {
      if (panels.get(source).deleteZoneContains(sceneX, sceneY)) return Target.DELETE;
      PanelView other = panels.get(source.opposite());
      boolean open = !workspace.panel(source.opposite()).readOnly();
      if (open && other.containsScene(sceneX, sceneY)) return Target.PANEL;
      return Target.NONE;
   }

   private void describe() {
      boolean delete = target == Target.DELETE;
      String verb = copies ? "Copy" : "Move";
      String icon = copies ? "copy" : "move";
      if (delete) {
         verb = "Delete";
         icon = "trash";
      }
      String what = carried.size() == 1 ? carried.getFirst().name() : carried.size() + " items";
      ghostText.setText(verb + " " + what);
      ghostText.setGraphic(icons.icon(icon, 14));
      ghost.getStyleClass().remove("delete");
      ghost.getStyleClass().remove("away");
      if (delete) ghost.getStyleClass().add("delete");
      if (target == Target.NONE) ghost.getStyleClass().add("away");
   }

   private void escape(KeyEvent event) {
      if (event.getCode() != KeyCode.ESCAPE) return;
      event.consume();
      end();
   }

   private void end() {
      dragging = false;
      ghost.setVisible(false);
      panels.get(source).showDeleteZone(false);
      panels.get(source).setDeleteArmed(false);
      panels.get(source.opposite()).setDropTarget(false);
      if (window != null) window.removeEventFilter(KeyEvent.KEY_PRESSED, escape);
      window = null;
   }

   private void drop(Side from, Target dropped) {
      if (dropped == Target.NONE) return;
      String id = copies ? DefaultCommands.COPY : DefaultCommands.MOVE;
      if (dropped == Target.DELETE) id = DefaultCommands.DELETE;
      PanelModel panel = workspace.panel(from);
      List<FileEntry> entries = carried;
      workspace.activate(from);
      registry.find(id).ifPresent(c -> panel.actOn(entries, () -> c.run(workspace)));
      afterDrop.run();
   }
}
