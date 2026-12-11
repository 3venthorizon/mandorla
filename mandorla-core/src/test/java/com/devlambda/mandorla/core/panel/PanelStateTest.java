package com.devlambda.mandorla.core.panel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.FileSystem;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Executor;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devlambda.mandorla.core.fs.DirectoryService;
import com.devlambda.mandorla.core.fs.FsEntry;
import com.devlambda.mandorla.core.fs.SortKey;
import com.google.common.jimfs.Configuration;
import com.google.common.jimfs.Jimfs;

class PanelStateTest {

   private final List<PanelChange> changes = new ArrayList<>();

   private FileSystem fileSystem;
   private Path root;
   private PanelState panel;

   @BeforeEach
   void setUp() throws IOException {
      fileSystem = Jimfs.newFileSystem(Configuration.unix());
      root = fileSystem.getPath("/work");
      Files.createDirectories(root.resolve("b-folder"));
      Files.createDirectories(root.resolve("a-folder/inner"));
      Files.writeString(root.resolve("file10.txt"), "0123456789");
      Files.writeString(root.resolve("file2.txt"), "01");
      Files.writeString(root.resolve(".hidden"), "x");

      panel = new PanelState(new DirectoryService(), Runnable::run, Runnable::run);
      panel.addListener((state, change) -> changes.add(change));
   }

   @AfterEach
   void tearDown() throws IOException {
      fileSystem.close();
   }

   @Test
   void startsEmptyWithoutLocation() {
      assertEquals(Optional.empty(), panel.location());
      assertTrue(panel.entries().isEmpty());
      assertFalse(panel.canGoUp());
      assertFalse(panel.loading());
   }

   @Test
   void navigateShowsDirectoriesFirstThenFilesInNaturalOrder() {
      panel.navigate(root);

      assertEquals(Optional.of(root), panel.location());
      assertEquals(List.of("a-folder", "b-folder", "file2.txt", "file10.txt"), names());
      assertFalse(panel.loading());
   }

   @Test
   void cursorDefaultsToFirstEntry() {
      panel.navigate(root);

      assertEquals(Optional.of(root.resolve("a-folder")), panel.cursor());
   }

   @Test
   void hiddenEntriesAppearWhenShown() {
      panel.navigate(root);

      panel.setShowHidden(true);

      assertEquals(List.of("a-folder", "b-folder", ".hidden", "file2.txt", "file10.txt"), names());
      assertTrue(changes.contains(PanelChange.FILTER));
   }

   @Test
   void toggleSortOnSameKeyReversesDirection() {
      panel.navigate(root);

      panel.toggleSort(SortKey.SIZE);
      assertEquals(SortKey.SIZE, panel.sortKey());
      assertTrue(panel.ascending());
      assertEquals(List.of("a-folder", "b-folder", "file2.txt", "file10.txt"), names());

      panel.toggleSort(SortKey.SIZE);
      assertFalse(panel.ascending());
      assertEquals(List.of("b-folder", "a-folder", "file10.txt", "file2.txt"), names());
   }

   @Test
   void goUpPutsCursorOnTheFolderJustLeft() {
      panel.navigate(root);
      panel.navigate(root.resolve("b-folder"));

      panel.goUp();

      assertEquals(Optional.of(root), panel.location());
      assertEquals(Optional.of(root.resolve("b-folder")), panel.cursor());
   }

   @Test
   void historyGoesBackAndForward() {
      panel.navigate(root);
      panel.navigate(root.resolve("a-folder"));
      panel.navigate(root.resolve("a-folder/inner"));
      assertTrue(panel.canGoBack());
      assertFalse(panel.canGoForward());

      panel.back();
      assertEquals(Optional.of(root.resolve("a-folder")), panel.location());
      assertTrue(panel.canGoForward());

      panel.back();
      assertEquals(Optional.of(root), panel.location());
      assertFalse(panel.canGoBack());

      panel.forward();
      assertEquals(Optional.of(root.resolve("a-folder")), panel.location());
   }

   @Test
   void navigatingAfterBackDiscardsForwardHistory() {
      panel.navigate(root);
      panel.navigate(root.resolve("a-folder"));
      panel.back();

      panel.navigate(root.resolve("b-folder"));

      assertFalse(panel.canGoForward());
   }

   @Test
   void refreshKeepsLocationCursorAndHistory() {
      panel.navigate(root);
      panel.setCursor(root.resolve("file2.txt"));

      panel.refresh();

      assertEquals(Optional.of(root), panel.location());
      assertEquals(Optional.of(root.resolve("file2.txt")), panel.cursor());
      assertFalse(panel.canGoBack());
   }

   @Test
   void failedNavigationKeepsLocationAndHistory() {
      panel.navigate(root);

      panel.navigate(root.resolve("missing"));

      assertEquals(Optional.of(root), panel.location());
      assertFalse(panel.canGoBack());
      assertTrue(panel.loadError().orElseThrow() instanceof NoSuchFileException);
      assertTrue(changes.contains(PanelChange.ERROR));
      assertFalse(panel.loading());
   }

   @Test
   void successfulNavigationClearsPreviousError() {
      panel.navigate(root.resolve("missing"));
      assertTrue(panel.loadError().isPresent());

      panel.navigate(root);

      assertTrue(panel.loadError().isEmpty());
   }

   @Test
   void cursorEntryReturnsTheEntryUnderTheCursor() {
      panel.navigate(root);
      panel.setCursor(root.resolve("file2.txt"));

      FsEntry entry = panel.cursorEntry().orElseThrow();

      assertEquals("file2.txt", entry.name());
   }

   @Test
   void emptyDirectoryHasNoCursor() throws IOException {
      Path empty = Files.createDirectory(root.resolve("empty"));

      panel.navigate(empty);

      assertEquals(Optional.of(empty), panel.location());
      assertTrue(panel.entries().isEmpty());
      assertEquals(Optional.empty(), panel.cursor());
   }

   @Test
   void newNavigationSupersedesOneStillLoading() {
      QueueExecutor loads = new QueueExecutor();
      PanelState slow = new PanelState(new DirectoryService(), loads, Runnable::run);

      slow.navigate(root.resolve("a-folder"));
      slow.navigate(root.resolve("b-folder"));
      loads.runAll();

      assertEquals(Optional.of(root.resolve("b-folder")), slow.location());
      assertFalse(slow.loading());
   }

   @Test
   void loadingFlagIsSetWhileTheLoadIsPending() {
      QueueExecutor loads = new QueueExecutor();
      PanelState slow = new PanelState(new DirectoryService(), loads, Runnable::run);

      slow.navigate(root);
      assertTrue(slow.loading());
      assertEquals(Optional.empty(), slow.location());

      loads.runAll();
      assertFalse(slow.loading());
      assertEquals(Optional.of(root), slow.location());
   }

   @Test
   void firstBatchIsPublishedBeforeTheListingCompletes() throws IOException {
      Path big = Files.createDirectory(root.resolve("big"));

      for (int i = 0; i < DirectoryService.DEFAULT_BATCH_SIZE + 5; i++) {
         Files.createFile(big.resolve("f" + i));
      }

      List<Integer> sizes = new ArrayList<>();
      panel.addListener((state, change) -> recordEntryCount(sizes, state, change));

      panel.navigate(big);

      assertEquals(List.of(DirectoryService.DEFAULT_BATCH_SIZE, DirectoryService.DEFAULT_BATCH_SIZE + 5), sizes);
   }

   private void recordEntryCount(List<Integer> sizes, PanelState state, PanelChange change) {
      if (change == PanelChange.ENTRIES) {
         sizes.add(state.entries().size());
      }
   }

   private List<String> names() {
      return panel.entries().stream().map(FsEntry::name).toList();
   }

   private static final class QueueExecutor implements Executor {

      private final Deque<Runnable> tasks = new ArrayDeque<>();

      @Override
      public void execute(Runnable task) {
         tasks.add(task);
      }

      private void runAll() {
         while (!tasks.isEmpty()) {
            tasks.poll().run();
         }
      }
   }
}
