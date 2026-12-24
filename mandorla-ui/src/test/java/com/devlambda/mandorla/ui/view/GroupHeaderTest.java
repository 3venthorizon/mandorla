package com.devlambda.mandorla.ui.view;

import com.devlambda.mandorla.core.fs.FileEntry;
import com.devlambda.mandorla.core.fs.NioFileSource;
import com.devlambda.mandorla.core.panel.Grouping;
import com.devlambda.mandorla.core.panel.PanelModel;
import com.devlambda.mandorla.core.panel.Side;
import com.devlambda.mandorla.core.panel.Sort;
import com.devlambda.mandorla.core.panel.Workspace;
import com.devlambda.mandorla.ui.Theme;
import com.devlambda.mandorla.ui.icon.LineIcons;
import com.google.common.jimfs.Configuration;
import com.google.common.jimfs.Jimfs;
import javafx.application.Platform;
import javafx.event.Event;
import javafx.event.EventType;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.MenuItem;
import javafx.scene.input.ContextMenuEvent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.PickResult;
import javafx.scene.layout.Region;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.FileSystem;
import java.nio.file.Files;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class GroupHeaderTest {

   private static final Executor DIRECT = Runnable::run;

   private PanelModel panel;
   private Region root;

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
   void headersNeverTakeTheCursor() throws Exception {
      CompletableFuture.runAsync(this::check, Platform::runLater).get(30, TimeUnit.SECONDS);
   }

   /// Rows: 0 Pictures, 1 a.jpg, 2 c.jpg, 3 Text, 4 b.txt.
   private void check() {
      show();
      assertEquals(List.of("Pictures", "a.jpg", "c.jpg", "Text", "b.txt"), rows());

      key(KeyCode.DOWN);
      key(KeyCode.DOWN);
      assertEquals("b.txt", cursor());
      assertEquals(4, list().getSelectionModel().getSelectedIndex());
      key(KeyCode.UP);
      assertEquals("c.jpg", cursor());
      key(KeyCode.HOME);
      assertEquals("a.jpg", cursor());
      key(KeyCode.END);
      assertEquals("b.txt", cursor());

      press(3, false);
      assertEquals("b.txt", cursor());
      press(2, false);
      assertEquals("c.jpg", cursor());
      press(4, true);
      assertEquals(List.of("c.jpg", "b.txt"),
            panel.markedEntries().stream()
                  .map(FileEntry::name)
                  .toList());
      press(0, true);
      assertEquals(2, panel.markedEntries().size(), "a header was marked");
   }

   @Test
   void theButtonAndTheColumnTitlesOfferTheGroups() throws Exception {
      CompletableFuture.runAsync(this::checkMenus, Platform::runLater).get(30, TimeUnit.SECONDS);
   }

   private void checkMenus() {
      // Closing the last window would otherwise end the toolkit for the tests after this one.
      Platform.setImplicitExit(false);
      show();
      Stage stage = new Stage();
      stage.setScene(root.getScene());
      stage.show();
      try {
         Button button = (Button) root.lookup(".group-button");
         assertTrue(grouped(button));
         button.fire();
         choose("Group by size");
         assertEquals(Grouping.SIZE, panel.grouping());

         Label size = (Label) root.lookup(".column.size");
         Event.fireEvent(size, new MouseEvent(MouseEvent.MOUSE_CLICKED, 0, 0, 0, 0, MouseButton.SECONDARY, 1,
               false, false, false, false, false, false, true, false, false, true, null));
         assertEquals(Sort.DEFAULT, panel.sort(), "the right button sorted");
         Event.fireEvent(size, new ContextMenuEvent(ContextMenuEvent.CONTEXT_MENU_REQUESTED, 5, 5, 5, 5, false,
               null));
         choose("Sort by size");
         assertEquals(Sort.Key.SIZE, panel.sort().key());
         Event.fireEvent(size, new ContextMenuEvent(ContextMenuEvent.CONTEXT_MENU_REQUESTED, 5, 5, 5, 5, false,
               null));
         choose("No groups");
         assertEquals(Grouping.NONE, panel.grouping());
         assertFalse(grouped(button));
      } finally {
         stage.close();
      }
   }

   private static boolean grouped(Button button) {
      return button.getPseudoClassStates().stream()
            .anyMatch(p -> "grouped".equals(p.getPseudoClassName()));
   }

   /// Picks from the menu that is open, and closes it.
   private static void choose(String text) {
      ContextMenu menu = Window.getWindows().stream()
            .filter(w -> w instanceof ContextMenu && w.isShowing())
            .map(ContextMenu.class::cast)
            .findFirst()
            .orElseThrow();
      MenuItem item = menu.getItems().stream()
            .filter(i -> text.equals(i.getText()))
            .findFirst()
            .orElseThrow();
      menu.hide();
      item.fire();
   }

   private void show() {
      FileSystem fs = Jimfs.newFileSystem(Configuration.unix());
      try {
         Files.createDirectories(fs.getPath("/p"));
         for (String name : List.of("a.jpg", "b.txt", "c.jpg")) {
            Files.createFile(fs.getPath("/p", name));
         }
      } catch (IOException e) {
         throw new IllegalStateException(e);
      }
      NioFileSource source = new NioFileSource(fs);
      panel = new PanelModel(source, DIRECT, DIRECT);
      Workspace workspace = new Workspace(panel, new PanelModel(source, DIRECT, DIRECT));
      root = (Region) new PanelView(panel, Side.LEFT, workspace, new LineIcons(), new Region(),
            new Region(), () -> { }).node();
      Theme.LIGHT.apply(new Scene(root, 500, 600));
      panel.setGrouping(Grouping.TYPE);
      panel.navigate(fs.getPath("/p"));
   }

   private String cursor() {
      return panel.cursorEntry().orElseThrow().name();
   }

   private List<String> rows() {
      return list().getItems().stream()
            .map(GroupHeaderTest::text)
            .toList();
   }

   private static String text(Row row) {
      return switch (row) {
         case Row.Item item -> item.entry().name();
         case Row.Header header -> header.label();
      };
   }

   @SuppressWarnings("unchecked")
   private ListView<Row> list() {
      return (ListView<Row>) root.lookup(".file-list");
   }

   private void key(KeyCode code) {
      Event.fireEvent(list(), new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, false, false, false));
   }

   private void press(int row, boolean shift) {
      root.applyCss();
      root.layout();
      Node cell = root.lookupAll(".file-cell").stream()
            .filter(n -> ((FileCell) n).getIndex() == row && n.isVisible())
            .findFirst()
            .orElseThrow();
      Bounds bounds = cell.localToScene(cell.getLayoutBounds());
      double sceneX = bounds.getMinX() + 80;
      double sceneY = bounds.getCenterY();
      for (EventType<MouseEvent> type : List.of(MouseEvent.MOUSE_PRESSED, MouseEvent.MOUSE_RELEASED,
            MouseEvent.MOUSE_CLICKED)) {
         Event.fireEvent(cell, new MouseEvent(null, cell, type, sceneX, sceneY, sceneX, sceneY,
               MouseButton.PRIMARY, 1, shift, false, false, false, true, false, false, true, false, true,
               new PickResult(cell, sceneX, sceneY)));
      }
   }
}
