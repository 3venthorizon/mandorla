package com.devlambda.mandorla.ui.view;

import com.devlambda.mandorla.core.command.DefaultCommands;
import com.devlambda.mandorla.core.fs.FileOpener;
import com.devlambda.mandorla.core.fs.NioFileSource;
import com.devlambda.mandorla.core.panel.PanelModel;
import com.devlambda.mandorla.core.panel.Side;
import com.devlambda.mandorla.core.panel.Workspace;
import com.devlambda.mandorla.ui.Theme;
import com.devlambda.mandorla.ui.icon.LineIcons;
import com.google.common.jimfs.Configuration;
import com.google.common.jimfs.Jimfs;
import javafx.application.Platform;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.layout.Region;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.FileSystem;
import java.nio.file.Files;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/// Switching the active side must change colours only: every region keeps its exact bounds.
class LayoutStabilityTest {

   private static final List<String> REGIONS = List.of(".panel-view", ".folder-tree", ".center-toolbar",
         ".breadcrumb", ".columns", ".file-row", ".panel-footer", ".tool-button");
   private static final Executor DIRECT = Runnable::run;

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
   void switchingSidesMovesNothing() throws Exception {
      CompletableFuture<List<Map<String, Bounds>>> result = new CompletableFuture<>();
      Platform.runLater(() -> result.complete(measure()));
      List<Map<String, Bounds>> both = result.get(30, TimeUnit.SECONDS);
      assertFalse(both.get(0).isEmpty());
      assertEquals(both.get(0), both.get(1));
   }

   private static List<Map<String, Bounds>> measure() {
      FileSystem fs = Jimfs.newFileSystem(Configuration.unix());
      try {
         Files.createDirectories(fs.getPath("/a/folder"));
         Files.write(fs.getPath("/a/file.txt"), new byte[10]);
         Files.createDirectories(fs.getPath("/b/other"));
      } catch (IOException e) {
         throw new IllegalStateException(e);
      }
      NioFileSource source = new NioFileSource(fs);
      Workspace workspace = new Workspace(new PanelModel(source, DIRECT, DIRECT),
            new PanelModel(source, DIRECT, DIRECT));
      FileOpener ignore = f -> { };
      MainView view = new MainView(workspace, DefaultCommands.create(ignore), new LineIcons(), DIRECT, DIRECT);
      Region root = (Region) view.node();
      Theme.LIGHT.apply(new Scene(root, 1440, 900));
      workspace.panel(Side.LEFT).navigate(fs.getPath("/a"));
      workspace.panel(Side.RIGHT).navigate(fs.getPath("/b"));

      Map<String, Bounds> leftActive = bounds(root);
      workspace.switchActive();
      Map<String, Bounds> rightActive = bounds(root);
      return List.of(leftActive, rightActive);
   }

   private static Map<String, Bounds> bounds(Region root) {
      root.resize(1440, 900);
      root.applyCss();
      root.layout();
      Map<String, Bounds> bounds = new LinkedHashMap<>();
      for (String selector : REGIONS) {
         int i = 0;
         for (Node node : root.lookupAll(selector)) {
            if (node.isVisible()) {
               bounds.put(selector + "#" + i++, node.localToScene(node.getLayoutBounds()));
            }
         }
      }
      return bounds;
   }
}
