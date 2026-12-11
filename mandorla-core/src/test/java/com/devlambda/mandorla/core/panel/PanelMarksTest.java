package com.devlambda.mandorla.core.panel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.FileSystem;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devlambda.mandorla.core.fs.DirectoryService;
import com.devlambda.mandorla.core.fs.FsEntry;
import com.devlambda.mandorla.core.fs.NamePattern;
import com.google.common.jimfs.Configuration;
import com.google.common.jimfs.Jimfs;

class PanelMarksTest {

   private final List<PanelChange> changes = new ArrayList<>();

   private FileSystem fileSystem;
   private Path root;
   private PanelState panel;

   @BeforeEach
   void setUp() throws IOException {
      fileSystem = Jimfs.newFileSystem(Configuration.unix());
      root = fileSystem.getPath("/work");
      Files.createDirectories(root.resolve("folder"));
      Files.writeString(root.resolve("a.txt"), "12345");
      Files.writeString(root.resolve("b.txt"), "123");
      Files.writeString(root.resolve("c.md"), "1");
      Files.writeString(root.resolve(".hidden.txt"), "12");

      panel = new PanelState(new DirectoryService(), Runnable::run, Runnable::run);
      panel.navigate(root);
      panel.addListener((state, change) -> changes.add(change));
   }

   @AfterEach
   void tearDown() throws IOException {
      fileSystem.close();
   }

   @Test
   void nothingIsMarkedInitially() {
      assertTrue(panel.marked().isEmpty());
      assertEquals(0, panel.markedSize());
   }

   @Test
   void toggleMarkMarksAndUnmarks() {
      panel.toggleMark(root.resolve("a.txt"));
      assertTrue(panel.isMarked(root.resolve("a.txt")));
      assertEquals(List.of(PanelChange.MARKS), changes);

      panel.toggleMark(root.resolve("a.txt"));
      assertFalse(panel.isMarked(root.resolve("a.txt")));
   }

   @Test
   void operationTargetsFallBackToTheCursorEntry() {
      panel.setCursor(root.resolve("b.txt"));

      List<FsEntry> targets = panel.operationTargets();

      assertEquals(List.of(root.resolve("b.txt")), targets.stream().map(FsEntry::path).toList());
   }

   @Test
   void operationTargetsAreTheMarkedEntriesInDisplayOrder() {
      panel.toggleMark(root.resolve("c.md"));
      panel.toggleMark(root.resolve("a.txt"));
      panel.setCursor(root.resolve("b.txt"));

      List<Path> targets = panel.operationTargets().stream().map(FsEntry::path).toList();

      assertEquals(List.of(root.resolve("a.txt"), root.resolve("c.md")), targets);
   }

   @Test
   void markedSizeSumsTheMarkedFiles() {
      panel.toggleMark(root.resolve("a.txt"));
      panel.toggleMark(root.resolve("b.txt"));
      panel.toggleMark(root.resolve("folder"));

      assertEquals(8, panel.markedSize());
   }

   @Test
   void toggleAndAdvanceMovesTheCursorDown() {
      panel.setCursor(root.resolve("a.txt"));

      panel.toggleMarkAtCursorAndAdvance();

      assertEquals(Set.of(root.resolve("a.txt")), panel.marked());
      assertEquals(Optional.of(root.resolve("b.txt")), panel.cursor());
   }

   @Test
   void toggleAndAdvanceStaysOnTheLastEntry() {
      panel.setCursor(root.resolve("c.md"));

      panel.toggleMarkAtCursorAndAdvance();

      assertEquals(Set.of(root.resolve("c.md")), panel.marked());
      assertEquals(Optional.of(root.resolve("c.md")), panel.cursor());
   }

   @Test
   void markMatchingSelectsFilesButNotFoldersOrHiddenEntries() {
      panel.markMatching(NamePattern.parse("*.txt"));

      assertEquals(Set.of(root.resolve("a.txt"), root.resolve("b.txt")), panel.marked());
   }

   @Test
   void showingHiddenFilesMakesThemMatchable() {
      panel.setShowHidden(true);

      panel.markMatching(NamePattern.parse("*.txt"));

      assertEquals(3, panel.marked().size());
   }

   @Test
   void unmarkMatchingKeepsOtherMarks() {
      panel.markAll();

      panel.unmarkMatching(NamePattern.parse("*.txt"));

      assertEquals(Set.of(root.resolve("folder"), root.resolve("c.md")), panel.marked());
   }

   @Test
   void invertLeavesFoldersAlone() {
      panel.toggleMark(root.resolve("a.txt"));
      panel.toggleMark(root.resolve("folder"));

      panel.invertMarks();

      assertEquals(Set.of(root.resolve("folder"), root.resolve("b.txt"), root.resolve("c.md")), panel.marked());
   }

   @Test
   void unchangedMarksDoNotNotify() {
      panel.clearMarks();
      panel.markMatching(NamePattern.parse("*.zip"));

      assertFalse(changes.contains(PanelChange.MARKS));
   }

   @Test
   void marksAreClearedWhenTheFolderChanges() {
      panel.markAll();

      panel.navigate(root.resolve("folder"));

      assertTrue(panel.marked().isEmpty());
   }

   @Test
   void marksSurviveARefresh() {
      panel.toggleMark(root.resolve("a.txt"));

      panel.refresh();

      assertEquals(Set.of(root.resolve("a.txt")), panel.marked());
   }

   @Test
   void marksOfEntriesThatDisappearAreDropped() throws IOException {
      panel.toggleMark(root.resolve("a.txt"));
      panel.toggleMark(root.resolve("b.txt"));
      Files.delete(root.resolve("a.txt"));

      panel.refresh();

      assertEquals(Set.of(root.resolve("b.txt")), panel.marked());
   }

   @Test
   void hidingAMarkedEntryUnmarksIt() {
      panel.setShowHidden(true);
      panel.toggleMark(root.resolve(".hidden.txt"));
      panel.toggleMark(root.resolve("a.txt"));

      panel.setShowHidden(false);

      assertEquals(Set.of(root.resolve("a.txt")), panel.marked());
   }
}
