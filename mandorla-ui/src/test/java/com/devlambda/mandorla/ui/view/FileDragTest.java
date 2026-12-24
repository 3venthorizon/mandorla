package com.devlambda.mandorla.ui.view;

import com.devlambda.mandorla.core.command.Command;
import com.devlambda.mandorla.core.command.CommandRegistry;
import com.devlambda.mandorla.core.command.DefaultCommands;
import com.devlambda.mandorla.core.fs.FileEntry;
import com.devlambda.mandorla.core.fs.NioFileSource;
import com.devlambda.mandorla.core.panel.PanelModel;
import com.devlambda.mandorla.core.panel.Side;
import com.devlambda.mandorla.core.panel.Workspace;
import com.devlambda.mandorla.ui.Theme;
import com.devlambda.mandorla.ui.icon.LineIcons;
import com.google.common.jimfs.Configuration;
import com.google.common.jimfs.Jimfs;
import javafx.application.Platform;
import javafx.event.Event;
import javafx.event.EventType;
import javafx.geometry.Bounds;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.PickResult;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.FileSystem;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class FileDragTest {

   private static final Executor DIRECT = Runnable::run;

   private final List<String> ran = new ArrayList<>();
   private final Map<Side, PanelView> views = new EnumMap<>(Side.class);
   private PanelModel left;
   private Region root;
   private Stage stage;

   @BeforeAll
   static void startToolkit() {
      Runnable nothing = () -> { };
      try {
         Platform.startup(nothing);
      } catch (IllegalStateException alreadyStarted) {
         // Started by an earlier test class.
      } catch (UnsupportedOperationException headless) {
         assumeTrue(false, "No graphics toolkit available");
      }
   }

   @Test
   void dropsRunTheCommandOnWhatWasDragged() throws Exception {
      CompletableFuture.runAsync(this::check, Platform::runLater).get(30, TimeUnit.SECONDS);
   }

   private void check() {
      show();
      Point2D other = centre(views.get(Side.RIGHT).node());
      drag(0, MouseButton.PRIMARY, other);
      assertEquals(List.of("copy [a]"), taken());

      left.toggleMark(1);
      left.toggleMark(2);
      drag(1, MouseButton.PRIMARY, other);
      assertEquals(List.of("copy [b, c]"), taken());

      drag(3, MouseButton.PRIMARY, other);
      assertEquals(List.of("copy [d]"), taken(), "An unmarked row is dragged alone");
      assertEquals(List.of("b", "c"), marks());

      drag(3, MouseButton.SECONDARY, other);
      assertEquals(List.of("move [d]"), taken());
      assertEquals(List.of("b", "c"), marks(), "A right drag does not mark");

      drag(4, MouseButton.PRIMARY, deleteZone());
      assertEquals(List.of("delete [e]"), taken());
      assertFalse(root.lookup(".delete-zone").isVisible());

      drag(0, MouseButton.PRIMARY, centre(views.get(Side.LEFT).node()));
      assertEquals(List.of(), taken(), "A drop on its own panel does nothing");

      Node cell = cell(0);
      press(cell, MouseButton.PRIMARY);
      move(cell, MouseButton.PRIMARY, other);
      assertTrue(root.lookup(".delete-zone").isVisible());
      Event.fireEvent(cell, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ESCAPE, false, false, false, false));
      release(cell, MouseButton.PRIMARY, other);
      assertEquals(List.of(), taken(), "Esc cancels a drag");
      assertEquals(List.of("b", "c"), marks());
      stage.close();
   }

   private void show() {
      FileSystem fs = Jimfs.newFileSystem(Configuration.unix());
      try {
         Files.createDirectories(fs.getPath("/q"));
         for (String name : List.of("a", "b", "c", "d", "e")) {
            Files.createDirectories(fs.getPath("/p"));
            Files.createFile(fs.getPath("/p", name));
         }
      } catch (IOException e) {
         throw new IllegalStateException(e);
      }
      NioFileSource source = new NioFileSource(fs);
      left = new PanelModel(source, DIRECT, DIRECT);
      PanelModel right = new PanelModel(source, DIRECT, DIRECT);
      Workspace workspace = new Workspace(left, right);
      CommandRegistry registry = new CommandRegistry();
      record(registry, DefaultCommands.COPY, "copy");
      record(registry, DefaultCommands.MOVE, "move");
      record(registry, DefaultCommands.DELETE, "delete");
      LineIcons icons = new LineIcons();
      Runnable open = () -> { };
      for (Side side : Side.values()) {
         PanelView view = new PanelView(workspace.panel(side), side, workspace, icons, new Region(), new Region(),
               open);
         HBox.setHgrow(view.node(), Priority.ALWAYS);
         views.put(side, view);
      }
      Runnable afterDrop = () -> { };
      FileDrag drag = new FileDrag(views, workspace, registry, icons, afterDrop);
      root = new StackPane(new HBox(views.get(Side.LEFT).node(), views.get(Side.RIGHT).node()), drag.layer());
      Scene scene = new Scene(root, 900, 600);
      Theme.LIGHT.apply(scene);
      stage = new Stage();
      stage.setScene(scene);
      left.navigate(fs.getPath("/p"));
      right.navigate(fs.getPath("/q"));
      root.applyCss();
      root.layout();
   }

   private void record(CommandRegistry registry, String id, String name) {
      Consumer<Workspace> action = w -> ran.add(name + " " + selected(w));
      registry.register(new Command(id, name, "copy", List.of(), w -> true, action));
   }

   private void drag(int index, MouseButton button, Point2D to) {
      Node cell = cell(index);
      press(cell, button);
      move(cell, button, to);
      release(cell, button, to);
   }

   private Node cell(int index) {
      root.applyCss();
      root.layout();
      return views.get(Side.LEFT).node().lookupAll(".file-cell").stream()
            .filter(n -> ((FileCell) n).getIndex() == index && n.isVisible())
            .findFirst()
            .orElseThrow();
   }

   private void press(Node cell, MouseButton button) {
      fire(cell, MouseEvent.MOUSE_PRESSED, centreOnName(cell), button, true);
   }

   private void move(Node cell, MouseButton button, Point2D to) {
      Point2D from = centreOnName(cell);
      fire(cell, MouseEvent.MOUSE_DRAGGED, from.add(10, 10), button, true);
      root.applyCss();
      root.layout();
      fire(cell, MouseEvent.MOUSE_DRAGGED, to, button, true);
   }

   private void release(Node cell, MouseButton button, Point2D at) {
      fire(cell, MouseEvent.MOUSE_RELEASED, at, button, false);
   }

   private static Point2D centreOnName(Node cell) {
      Bounds bounds = cell.localToScene(cell.getLayoutBounds());
      return new Point2D(bounds.getMinX() + 80, bounds.getCenterY());
   }

   private static Point2D centre(Node node) {
      Bounds bounds = node.localToScene(node.getLayoutBounds());
      return new Point2D(bounds.getCenterX(), bounds.getCenterY());
   }

   private Point2D deleteZone() {
      return centre(root.lookup(".delete-zone"));
   }

   private static void fire(Node cell, EventType<MouseEvent> type, Point2D at, MouseButton button, boolean down) {
      Node target = cell.lookup(".name");
      double x = at.getX();
      double y = at.getY();
      Event.fireEvent(target, new MouseEvent(null, target, type, x, y, x, y, button, 1, false, false, false, false,
            down && button == MouseButton.PRIMARY, false, down && button == MouseButton.SECONDARY, true, false,
            type == MouseEvent.MOUSE_PRESSED, new PickResult(target, x, y)));
   }

   private List<String> taken() {
      List<String> taken = List.copyOf(ran);
      ran.clear();
      return taken;
   }

   private static List<String> selected(Workspace workspace) {
      return workspace.active().selection().stream()
            .map(FileEntry::name)
            .toList();
   }

   private List<String> marks() {
      return left.markedEntries().stream()
            .map(FileEntry::name)
            .toList();
   }
}
