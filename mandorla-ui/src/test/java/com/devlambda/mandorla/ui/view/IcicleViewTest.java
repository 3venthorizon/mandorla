package com.devlambda.mandorla.ui.view;

import com.devlambda.mandorla.core.fs.NioFileSource;
import com.devlambda.mandorla.core.panel.PanelModel;
import com.devlambda.mandorla.core.stats.Statistics;
import com.google.common.jimfs.Configuration;
import com.google.common.jimfs.Jimfs;
import javafx.application.Platform;
import javafx.css.PseudoClass;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.file.FileSystem;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.Executor;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class IcicleViewTest {

   private static final Executor DIRECT = Runnable::run;
   private static final PseudoClass PICKED = PseudoClass.getPseudoClass("picked");

   private final FileSystem fs = Jimfs.newFileSystem(Configuration.unix());
   private final Path big = fs.getPath("/p/big");
   private final Path small = fs.getPath("/p/small");
   private PanelModel panel;
   private Statistics statistics;
   private IcicleView view;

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

   @BeforeEach
   void showIcicle() throws Exception {
      Files.createDirectories(big);
      Files.createDirectories(small);
      Files.write(big.resolve("a.bin"), new byte[300]);
      Files.write(small.resolve("b.bin"), new byte[100]);
      onFxThread(this::build);
   }

   private Void build() {
      panel = new PanelModel(new NioFileSource(fs), DIRECT, DIRECT);
      statistics = new Statistics(panel, DIRECT, DIRECT, Clock.systemUTC());
      view = new IcicleView(statistics);
      panel.navigate(fs.getPath("/p"));
      statistics.setShown(true);
      statistics.setDeep(true);
      return null;
   }

   @Test
   void aClickShowsAtOnceAndFiltersAfterTheTimeForADoubleClick() throws Exception {
      Node block = onFxThread(() -> click(0, 1));
      assertTrue(onFxThread(() -> block.getPseudoClassStates().contains(PICKED)));
      for (int i = 0; i < 100 && onFxThread(() -> statistics.folders().isEmpty()); i++) {
         Thread.sleep(50);
      }
      assertEquals(Set.of(big), onFxThread(() -> Set.copyOf(statistics.folders())));
      assertSame(block, onFxThread(() -> blocks().getFirst()), "the block was replaced");
   }

   /// Then the toolkit reports each click as the first.
   @Test
   void twoClicksOpenTheFolderEvenIfTheWindowWasBusyBetweenThem() throws Exception {
      onFxThread(this::clickBusyClick);
      assertEquals(big, onFxThread(panel::location));
      assertTrue(onFxThread(() -> statistics.folders().isEmpty() && statistics.deep()));
   }

   private Void clickBusyClick() throws InterruptedException {
      click(0, 1);
      assertTrue(statistics.folders().isEmpty(), "filtered before the second click");
      Thread.sleep(900);
      click(0, 1);
      return null;
   }

   @Test
   void clearingTheFilterForgetsAClickThatHasNotFilteredYet() throws Exception {
      onFxThread(() -> click(1, 1));
      onFxThread(this::clear);
      Thread.sleep(1200);
      assertTrue(onFxThread(() -> panel.filter().isEmpty() && statistics.folders().isEmpty()));
   }

   private Void clear() {
      statistics.clear();
      return null;
   }

   private List<Node> blocks() {
      return ((Parent) view.node()).getChildrenUnmodifiable().stream()
            .filter(n -> n.getStyleClass().contains("icicle-block"))
            .toList();
   }

   private Node click(int index, int count) {
      Node block = blocks().get(index);
      block.fireEvent(new MouseEvent(MouseEvent.MOUSE_CLICKED, 5, 5, 5, 5, MouseButton.PRIMARY, count,
            false, false, false, false, false, false, false, false, false, true, null));
      return block;
   }

   private static <T> T onFxThread(Callable<T> action) throws Exception {
      FutureTask<T> task = new FutureTask<>(action);
      Platform.runLater(task);
      return task.get(20, TimeUnit.SECONDS);
   }
}
