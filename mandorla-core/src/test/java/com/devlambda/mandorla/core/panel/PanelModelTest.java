package com.devlambda.mandorla.core.panel;

import com.devlambda.mandorla.core.command.Command;
import com.devlambda.mandorla.core.command.DefaultCommands;
import com.devlambda.mandorla.core.fs.FakeArchives;
import com.devlambda.mandorla.core.fs.FileEntry;
import com.devlambda.mandorla.core.fs.FileOpener;
import com.devlambda.mandorla.core.fs.FileSources;
import com.devlambda.mandorla.core.panel.PanelListener.Change;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PanelModelTest {

   private final Fixture fx = new Fixture();

   @Test
   void listsFoldersFirstInNaturalOrder() {
      fx.file("/p/file10.txt", 1);
      fx.file("/p/file2.txt", 1);
      fx.dir("/p/zeta");
      fx.dir("/p/alpha");
      PanelModel panel = fx.panel();
      panel.navigate(fx.fs.getPath("/p"));
      assertEquals(List.of("alpha", "zeta", "file2.txt", "file10.txt"), names(panel));
      assertEquals(0, panel.cursor());
   }

   @Test
   void upPutsTheCursorOnTheFolderJustLeft() {
      fx.dir("/p/a");
      fx.dir("/p/b/inner");
      PanelModel panel = fx.panel();
      panel.navigate(fx.fs.getPath("/p/b"));
      panel.up();
      assertEquals(fx.fs.getPath("/p"), panel.location());
      assertEquals("b", panel.cursorEntry().orElseThrow().name());
   }

   @Test
   void backAndForwardRetraceNavigation() {
      fx.dir("/p/a");
      PanelModel panel = fx.panel();
      panel.navigate(fx.fs.getPath("/p"));
      panel.navigate(fx.fs.getPath("/p/a"));
      panel.back();
      assertEquals(fx.fs.getPath("/p"), panel.location());
      assertTrue(panel.canGoForward());
      panel.forward();
      assertEquals(fx.fs.getPath("/p/a"), panel.location());
   }

   @Test
   void goingToATypedPathResolvesItAgainstTheFolderShown() {
      fx.dir("/p/a/b");
      PanelModel panel = fx.panel();
      panel.navigate(fx.fs.getPath("/p/a"));
      List<String> events = new ArrayList<>();
      panel.goTo(" \"b/../b\" ", () -> events.add("opened"), events::add);
      assertEquals(fx.fs.getPath("/p/a/b"), panel.location());
      assertEquals(List.of("opened"), events);
      panel.back();
      assertEquals(fx.fs.getPath("/p/a"), panel.location());
   }

   @Test
   void aPathThroughAnArchiveOpensItAndUpLeavesItOnTheArchive() throws IOException {
      FileSources sources = new FileSources(fx.source);
      FakeArchives archives = new FakeArchives(sources, fx.file("/p/photos.zip", 3));
      Files.createDirectories(archives.inside.getPath("/kyoto"));
      Files.writeString(archives.inside.getPath("/kyoto/temple.jpg"), "jpg");
      PanelModel panel = new PanelModel(sources, archives, Fixture.DIRECT, Fixture.DIRECT, Clock.systemDefaultZone());
      panel.navigate(fx.dir("/q"));
      List<String> events = new ArrayList<>();
      panel.goTo("/p/photos.zip/kyoto/temple.jpg", () -> events.add("opened"), events::add);
      assertEquals(List.of("opened"), events);
      assertEquals(archives.inside.getPath("/kyoto"), panel.location());
      assertEquals("temple.jpg", panel.cursorEntry().orElseThrow().name());
      assertEquals(Optional.of(fx.fs.getPath("/p/photos.zip")), panel.archive());
      assertEquals(Optional.of(fx.fs.getPath("/p")), panel.localFolder());
      assertTrue(panel.readOnly());
      assertFalse(panel.local());
      panel.up();
      panel.up();
      assertEquals(fx.fs.getPath("/p"), panel.location());
      assertEquals("photos.zip", panel.cursorEntry().orElseThrow().name());
      assertTrue(panel.local());
   }

   @Test
   void goingToAFileOpensItsFolderWithTheCursorOnIt() {
      fx.file("/p/a.txt", 1);
      fx.file("/p/b.txt", 1);
      fx.dir("/q");
      PanelModel panel = fx.panel();
      panel.navigate(fx.fs.getPath("/q"));
      List<String> events = new ArrayList<>();
      panel.goTo("/p/b.txt", () -> events.add("opened"), events::add);
      assertEquals(fx.fs.getPath("/p"), panel.location());
      assertEquals("b.txt", panel.cursorEntry().orElseThrow().name());
      assertEquals(List.of("opened"), events);
   }

   @Test
   void goingToNothingLeavesThePanelWhereItIs() {
      fx.dir("/p");
      PanelModel panel = fx.panel();
      panel.navigate(fx.fs.getPath("/p"));
      List<String> events = new ArrayList<>();
      panel.goTo("/missing", () -> events.add("opened"), events::add);
      assertEquals(fx.fs.getPath("/p"), panel.location());
      assertEquals(List.of("There is no such folder"), events);
   }

   @Test
   void markingTogglesAndAdvances() {
      fx.file("/p/a.txt", 10);
      fx.file("/p/b.txt", 20);
      PanelModel panel = fx.panel();
      panel.navigate(fx.fs.getPath("/p"));
      panel.toggleMark();
      assertEquals(1, panel.cursor());
      panel.toggleMark();
      assertEquals(30, panel.markedSize());
      panel.setCursor(0);
      panel.toggleMark();
      assertEquals(List.of("b.txt"),
            panel.markedEntries().stream()
                  .map(FileEntry::name)
                  .toList());
   }

   @Test
   void extendingMarksMovesTheEndOfOneRangeAndKeepsEarlierMarks() {
      for (String name : List.of("a", "b", "c", "d", "e")) {
         fx.file("/p/" + name, 1);
      }
      PanelModel panel = fx.panel();
      panel.navigate(fx.fs.getPath("/p"));
      panel.toggleMark(4);
      panel.setCursor(1);
      panel.extendMarks(3);
      assertEquals(List.of("b", "c", "d", "e"), marks(panel));
      panel.extendMarks(0);
      assertEquals(List.of("a", "b", "e"), marks(panel));
      panel.extendMarks(-1);
      assertEquals(0, panel.cursor());
      panel.setCursor(2);
      panel.extendMarks(3);
      assertEquals(List.of("a", "b", "c", "d", "e"), marks(panel));
      panel.clearMarks();
      panel.extendMarks(2);
      assertEquals(List.of("c", "d"), marks(panel));
   }

   private static List<String> marks(PanelModel panel) {
      return panel.markedEntries().stream()
            .map(FileEntry::name)
            .toList();
   }

   @Test
   void invertingFlipsEveryMark() {
      for (String name : List.of("a", "b", "c")) {
         fx.file("/p/" + name, 1);
      }
      fx.dir("/q");
      PanelModel panel = fx.panel();
      panel.navigate(fx.fs.getPath("/p"));
      FileOpener ignore = f -> { };
      Command invert = DefaultCommands.create(ignore).find(DefaultCommands.MARK_INVERT).orElseThrow();
      Workspace workspace = new Workspace(panel, fx.panel());
      assertTrue(invert.run(workspace));
      assertEquals(List.of("a", "b", "c"), marks(panel));
      panel.toggleMark(1);
      panel.invertMarks();
      assertEquals(List.of("b"), marks(panel));
      panel.markAll();
      panel.invertMarks();
      assertEquals(List.of(), marks(panel));

      panel.navigate(fx.fs.getPath("/q"));
      List<Change> changes = new ArrayList<>();
      panel.addListener((p, change) -> changes.add(change));
      assertFalse(invert.run(workspace));
      panel.invertMarks();
      assertEquals(List.of(), changes);
   }

   @Test
   void actingOnEntriesLeavesTheMarks() {
      fx.file("/p/a", 1);
      fx.file("/p/b", 1);
      PanelModel panel = fx.panel();
      panel.navigate(fx.fs.getPath("/p"));
      panel.toggleMark(0);
      FileEntry b = panel.entries().get(1);
      List<List<FileEntry>> seen = new ArrayList<>();
      panel.actOn(List.of(b), () -> seen.add(panel.selection()));
      assertEquals(List.of(List.of(b)), seen);
      assertEquals(List.of("a"), marks(panel));
      assertEquals(List.of("a"),
            panel.selection().stream()
                  .map(FileEntry::name)
                  .toList());
   }

   @Test
   void marksAreClearedOnNavigationButSurviveRefresh() {
      fx.file("/p/a.txt", 1);
      fx.dir("/q");
      PanelModel panel = fx.panel();
      panel.navigate(fx.fs.getPath("/p"));
      panel.markAll();
      panel.refresh();
      assertEquals(1, panel.markedEntries().size());
      panel.navigate(fx.fs.getPath("/q"));
      panel.navigate(fx.fs.getPath("/p"));
      assertTrue(panel.markedEntries().isEmpty());
   }

   @Test
   void hiddenEntriesAreFilteredUnlessShown() {
      fx.file("/p/.secret", 1);
      fx.file("/p/plain", 1);
      PanelModel panel = fx.panel();
      panel.navigate(fx.fs.getPath("/p"));
      assertEquals(List.of("plain"), names(panel));
      panel.setShowHidden(true);
      assertEquals(List.of(".secret", "plain"), names(panel));
   }

   @Test
   void sortKeepsTheCursorOnTheSameEntry() {
      fx.file("/p/big", 100);
      fx.file("/p/small", 1);
      PanelModel panel = fx.panel();
      panel.navigate(fx.fs.getPath("/p"));
      panel.setCursor(1);
      panel.setSort(new Sort(Sort.Key.SIZE, true));
      assertEquals("small", names(panel).getFirst());
      assertEquals("small", panel.cursorEntry().orElseThrow().name());
   }

   @Test
   void aMissingFolderReportsAnErrorAndAnEmptyList() {
      PanelModel panel = fx.panel();
      panel.navigate(fx.fs.getPath("/nowhere"));
      assertTrue(panel.error().isPresent());
      assertTrue(panel.entries().isEmpty());
      assertFalse(panel.loading());
   }

   @Test
   void aStaleListingIsDropped() {
      fx.dir("/p/old");
      fx.dir("/q/new");
      List<Runnable> pending = new ArrayList<>();
      PanelModel panel = new PanelModel(fx.source, pending::add, Fixture.DIRECT);
      panel.navigate(fx.fs.getPath("/p"));
      panel.navigate(fx.fs.getPath("/q"));
      pending.get(1).run();
      pending.get(0).run();
      assertEquals(fx.fs.getPath("/q"), panel.location());
      assertEquals(List.of("new"), names(panel));
   }

   @Test
   void groupsComeFirstAndTheSortOrdersWithinThem() {
      fx.file("/p/b.jpg", 1);
      fx.file("/p/notes.txt", 1);
      fx.file("/p/a.png", 3);
      fx.dir("/p/zeta");
      PanelModel panel = fx.panel();
      panel.navigate(fx.fs.getPath("/p"));
      panel.setSort(new Sort(Sort.Key.SIZE, false));
      panel.setCursor(fx.fs.getPath("/p/notes.txt"));
      panel.setGrouping(Grouping.TYPE);
      assertEquals(List.of("zeta", "a.png", "b.jpg", "notes.txt"), names(panel));
      assertEquals(List.of(new Grouping.Run("Folders", 0, 1), new Grouping.Run("Pictures", 1, 2),
            new Grouping.Run("Text", 3, 1)), panel.groups());
      assertEquals("notes.txt", panel.cursorEntry().orElseThrow().name());
      panel.setGrouping(Grouping.NONE);
      assertEquals(List.of(), panel.groups());
      assertEquals(List.of("zeta", "a.png", "notes.txt", "b.jpg"), names(panel));
   }

   @Test
   void groupsFollowTheFilter() {
      fx.file("/p/b.jpg", 1);
      fx.file("/p/notes.txt", 1);
      PanelModel panel = fx.panel();
      panel.navigate(fx.fs.getPath("/p"));
      panel.setGrouping(Grouping.TYPE);
      panel.setFilter(new PanelFilter(Optional.empty(), e -> e.name().endsWith(".txt"), "text"));
      assertEquals(List.of(new Grouping.Run("Text", 0, 1)), panel.groups());
   }

   private static List<String> names(PanelModel panel) {
      return panel.entries().stream()
            .map(FileEntry::name)
            .toList();
   }
}
