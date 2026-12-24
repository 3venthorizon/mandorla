package com.devlambda.mandorla.ui.view;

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
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.PickResult;
import javafx.scene.layout.Region;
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
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class PanelMouseTest {

   private static final Executor DIRECT = Runnable::run;
   private static final int ON_NAME = 80;
   private static final int ON_STRIP = 12;

   private PanelModel panel;
   private Region root;
   private int opened;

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
   void clicksMarkAsInOtherFileManagers() throws Exception {
      CompletableFuture.runAsync(this::check, Platform::runLater).get(30, TimeUnit.SECONDS);
   }

   private void check() {
      show();
      click(2, ON_NAME, false, true, 1);
      assertEquals(List.of("c"), marks(), "Ctrl+click took along a cursor nobody placed");
      panel.clearMarks();

      click(0, ON_NAME, false, false, 1);
      assertEquals(List.of(), marks());
      click(2, ON_NAME, false, true, 1);
      assertEquals(List.of("a", "c"), marks());
      click(2, ON_NAME, false, true, 2);
      assertEquals(List.of("a"), marks());
      assertEquals(2, panel.cursor());

      click(4, ON_NAME, true, false, 1);
      assertEquals(List.of("a", "c", "d", "e"), marks());
      click(1, ON_NAME, true, false, 1);
      assertEquals(List.of("a", "b", "c"), marks());

      click(4, ON_STRIP, false, false, 1);
      click(4, ON_STRIP, false, false, 2);
      click(3, ON_STRIP, false, false, 1);
      assertEquals(List.of("a", "b", "c", "d"), marks());
      assertEquals(0, opened);

      click(1, ON_NAME, false, false, 2);
      assertEquals(1, opened);
      assertEquals(1, panel.cursor());

      panel.clearMarks();
      click(3, ON_NAME, MouseButton.SECONDARY, false, false, 1);
      click(0, ON_NAME, MouseButton.SECONDARY, false, false, 1);
      assertEquals(List.of("a", "d"), marks());
      click(3, ON_NAME, MouseButton.SECONDARY, false, false, 1);
      assertEquals(List.of("a"), marks());
      assertEquals(1, opened);
   }

   private void show() {
      FileSystem fs = Jimfs.newFileSystem(Configuration.unix());
      try {
         Files.createDirectories(fs.getPath("/p"));
         for (String name : List.of("a", "b", "c", "d", "e")) {
            Files.createFile(fs.getPath("/p", name));
         }
      } catch (IOException e) {
         throw new IllegalStateException(e);
      }
      NioFileSource source = new NioFileSource(fs);
      panel = new PanelModel(source, DIRECT, DIRECT);
      Workspace workspace = new Workspace(panel, new PanelModel(source, DIRECT, DIRECT));
      root = (Region) new PanelView(panel, Side.LEFT, workspace, new LineIcons(), new Region(),
            new Region(), this::open).node();
      Theme.LIGHT.apply(new Scene(root, 500, 600));
      panel.navigate(fs.getPath("/p"));
   }

   private void open() {
      opened++;
   }

   private void click(int index, double x, boolean shift, boolean ctrl, int count) {
      click(index, x, MouseButton.PRIMARY, shift, ctrl, count);
   }

   private void click(int index, double x, MouseButton button, boolean shift, boolean ctrl, int count) {
      root.applyCss();
      root.layout();
      Node cell = root.lookupAll(".file-cell").stream()
            .filter(n -> ((FileCell) n).getIndex() == index && n.isVisible())
            .findFirst()
            .orElseThrow();
      Bounds bounds = cell.localToScene(cell.getLayoutBounds());
      Node target = cell.lookup(x == ON_STRIP ? ".mark-zone" : ".name");
      for (EventType<MouseEvent> type : List.of(MouseEvent.MOUSE_PRESSED, MouseEvent.MOUSE_RELEASED,
            MouseEvent.MOUSE_CLICKED)) {
         double sceneX = bounds.getMinX() + x;
         double sceneY = bounds.getCenterY();
         Event.fireEvent(target, new MouseEvent(null, target, type, sceneX, sceneY, sceneX, sceneY,
               button, count, shift, ctrl, false, false, button == MouseButton.PRIMARY, false,
               button == MouseButton.SECONDARY, true, false, true,
               new PickResult(target, sceneX, sceneY)));
      }
   }

   private List<String> marks() {
      return panel.markedEntries().stream()
            .map(FileEntry::name)
            .toList();
   }
}
