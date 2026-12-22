package com.devlambda.mandorla.core.stats;

import com.devlambda.mandorla.core.fs.FileEntry;
import com.devlambda.mandorla.core.fs.NioFileSource;
import com.devlambda.mandorla.core.panel.PanelModel;
import com.devlambda.mandorla.core.stats.Icicle.Block;
import com.google.common.jimfs.Configuration;
import com.google.common.jimfs.Jimfs;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.FileSystem;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Executor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StatisticsTest {

   private static final Executor DIRECT = Runnable::run;

   private final FileSystem fs = Jimfs.newFileSystem(Configuration.unix());
   private final PanelModel panel = new PanelModel(new NioFileSource(fs), DIRECT, DIRECT);
   private final Statistics statistics = new Statistics(panel, DIRECT, DIRECT,
         Clock.fixed(Instant.now(), ZoneOffset.UTC));

   @Test
   void theBoxesFilterThePanel() {
      file("/p/Lisbon.jpg", 10);
      file("/p/lisbon.txt", 10);
      file("/p/porto.jpg", 10);
      dir("/p/lisbon-old");
      open("/p");
      statistics.setName("lisbon");
      assertEquals(List.of("lisbon-old", "Lisbon.jpg", "lisbon.txt"), names());
      statistics.setExtensions(".JPG, png");
      assertEquals(List.of("Lisbon.jpg"), names());
      assertEquals("\"lisbon\" · .jpg .png", panel.filter().orElseThrow().description());
      assertEquals(4, panel.unfilteredCount());
      statistics.clear();
      assertTrue(panel.filter().isEmpty());
      assertEquals(4, names().size());
   }

   @Test
   void namesWithWildcardsMatchAsAWhole() {
      assertTrue(Statistics.named("*.JPG").test("a.jpg"));
      assertFalse(Statistics.named("*.jpg").test("a.jpg.txt"));
      assertTrue(Statistics.named("IMG_??.png").test("img_12.png"));
      assertTrue(Statistics.named("a+b").test("xa+by"));
      assertTrue(Statistics.named("").test("anything"));
   }

   @Test
   void eachDimensionCountsWhatTheOthersLetThrough() {
      file("/p/a.txt", 1);
      file("/p/b.txt", 1);
      file("/p/c.jpg", 1 << 20);
      open("/p");
      Dimension size = dimension("size");
      Dimension type = dimension("type");
      int txt = type.column(entry("a.txt"));
      statistics.setPicks(type, Set.of(txt));
      assertEquals(List.of("a.txt", "b.txt"), names());
      // Size counts only what Type lets through; Type ignores its own pick.
      assertEquals(2, Arrays.stream(statistics.counts(size)).sum());
      assertEquals(3, Arrays.stream(statistics.counts(type)).sum());
      int big = size.column(entry("c.jpg"));
      statistics.setPicks(size, Set.of(big));
      assertEquals(List.of(), names());
      assertEquals(1, statistics.counts(type)[type.column(entry("c.jpg"))]);
      assertEquals(0, statistics.counts(type)[txt]);
      assertEquals(2, statistics.counts(size)[size.column(entry("a.txt"))]);
   }

   @Test
   void picksOnOneDimensionAreAlternatives() {
      file("/p/a.txt", 1);
      file("/p/b.jpg", 1);
      file("/p/c.png", 1);
      open("/p");
      Dimension type = dimension("type");
      statistics.setPicks(type, Set.of(type.column(entry("a.txt")), type.column(entry("c.png"))));
      assertEquals(List.of("a.txt", "c.png"), names());
   }

   @Test
   void subfoldersAreWalkedAndListedFilteredAtEveryLevel() {
      file("/p/top.jpg", 5);
      file("/p/x/one.jpg", 5);
      file("/p/x/y/two.jpg", 5);
      file("/p/x/y/two.txt", 5);
      file("/p/.hidden/three.jpg", 5);
      open("/p");
      statistics.setDeep(true);
      assertFalse(statistics.surveying());
      assertTrue(statistics.dimensions().stream().anyMatch(d -> d.id().equals("depth")));
      assertEquals(List.of("x", "y", "one.jpg", "top.jpg", "two.jpg", "two.txt"), names());
      statistics.setExtensions("jpg");
      assertEquals(List.of("one.jpg", "top.jpg", "two.jpg"), names());
      Dimension depth = dimension("depth");
      statistics.setPicks(depth, Set.of(2));
      assertEquals(List.of("two.jpg"), names());
      assertTrue(panel.filter().orElseThrow().description().endsWith("depth 2 · with subfolders"));
   }

   @Test
   void theIcicleSizesFoldersByWhatIsKeptAndPickingOneFilters() {
      file("/p/big/a.bin", 300);
      file("/p/big/inner/b.bin", 200);
      file("/p/small/c.bin", 100);
      file("/p/small/d.txt", 1000);
      file("/p/own.bin", 50);
      dir("/p/empty");
      open("/p");
      statistics.setDeep(true);
      statistics.setExtensions("bin");
      Icicle icicle = statistics.icicle().orElseThrow();
      Block root = icicle.root();
      assertEquals(650, root.bytes());
      assertEquals(List.of("big", "small"), root.children().stream().map(Block::name).toList());
      assertEquals(500, root.children().getFirst().bytes());
      assertEquals(List.of("inner"), root.children().getFirst().children().stream().map(Block::name).toList());
      assertEquals(1, root.files());
      assertEquals(50, root.fileBytes());
      assertEquals(List.of("empty"), icicle.without());
      statistics.setFolders(Set.of(path("/p/big")));
      assertEquals(List.of("a.bin", "b.bin"), names());
      // The icicle ignores its own pick.
      assertEquals(650, statistics.icicle().orElseThrow().root().bytes());
      statistics.setBySize(false);
      assertEquals(List.of("big", "small"),
            statistics.icicle().orElseThrow().root().children().stream().map(Block::name).toList());
   }

   @Test
   void zoomingShowsTheFolderAtTheTop() {
      file("/p/a/b/c.bin", 10);
      open("/p");
      statistics.setDeep(true);
      statistics.zoomTo(path("/p/a"));
      assertEquals("a", statistics.icicle().orElseThrow().root().name());
      statistics.zoomTo(path("/elsewhere"));
      assertEquals("p", statistics.icicle().orElseThrow().root().name());
   }

   @Test
   void aRefreshKeepsTheFilterAndLeavingTheFolderEndsIt() {
      file("/p/a.txt", 1);
      file("/p/b.jpg", 1);
      dir("/q");
      open("/p");
      statistics.setExtensions("txt");
      file("/p/c.txt", 1);
      panel.refresh();
      assertEquals(List.of("a.txt", "c.txt"), names());
      panel.navigate(path("/q"));
      assertEquals("", statistics.extensions());
      // While shown, the next folder starts afresh, with its subfolders.
      assertEquals("with subfolders", panel.filter().orElseThrow().description());
      statistics.setShown(false);
      assertTrue(panel.filter().isEmpty());
      assertFalse(statistics.active());
   }

   @Test
   void typePicksFollowTheirLabelWhenTheTypesChange() {
      file("/p/a.txt", 1);
      file("/p/b.jpg", 1);
      file("/p/c.jpg", 1);
      open("/p");
      Dimension type = dimension("type");
      statistics.setPicks(type, Set.of(type.column(entry("a.txt"))));
      file("/p/d.txt", 1);
      file("/p/e.txt", 1);
      panel.refresh();
      assertEquals(List.of("a.txt", "d.txt", "e.txt"), names());
      assertEquals("type .txt", "type " + dimension("type").describe(statistics.picks(dimension("type"))));
   }

   @Test
   void hiddenFilesCountOnlyWhileShown() {
      file("/p/.secret", 1);
      file("/p/open", 1);
      open("/p");
      assertEquals(1, statistics.total());
      panel.setShowHidden(true);
      assertEquals(2, statistics.total());
   }

   @Test
   void theOrderOfTheChartsCanBeChanged() {
      open("/p");
      statistics.setOrder(List.of("accessed", "nonsense", "size"));
      assertEquals(List.of("accessed", "size", "type", "modified", "created"),
            statistics.dimensions().stream().map(Dimension::id).toList());
   }

   @Test
   void theWalkStopsAtHiddenFoldersUnlessTheyAreShown() {
      file("/p/.git/objects/x", 1);
      file("/p/src/a.java", 1);
      List<FileEntry> found = new ArrayList<>();
      Survey.start(new NioFileSource(fs), path("/p"), false, DIRECT, DIRECT, (batch, p) -> found.addAll(batch));
      assertEquals(Set.of(".git", "src", "a.java"), Set.copyOf(found.stream().map(FileEntry::name).toList()));
      found.clear();
      Survey.start(new NioFileSource(fs), path("/p"), true, DIRECT, DIRECT, (batch, p) -> found.addAll(batch));
      assertEquals(5, found.size());
   }

   @Test
   void subfoldersAreTakenInOnceShownAndLeftWhenHiddenWithNothingChosen() {
      file("/p/x/a.txt", 1);
      file("/p/b.txt", 1);
      dir("/p");
      panel.navigate(path("/p"));
      statistics.setShown(true);
      assertTrue(statistics.deep());
      assertEquals(List.of("x", "a.txt", "b.txt"), names());
      statistics.setShown(false);
      assertFalse(statistics.deep());
      assertTrue(panel.filter().isEmpty());
      statistics.setShown(true);
      statistics.setName("a");
      statistics.setShown(false);
      assertTrue(statistics.deep());
      assertEquals(List.of("a.txt"), names());
   }

   /// Opens the statistics of `folder`, of its own entries only.
   private void open(String folder) {
      dir(folder);
      panel.navigate(path(folder));
      statistics.setShown(true);
      statistics.setDeep(false);
   }

   private Dimension dimension(String id) {
      return statistics.dimensions().stream().filter(d -> d.id().equals(id)).findFirst().orElseThrow();
   }

   private FileEntry entry(String name) {
      return panel.allEntries().stream().filter(e -> e.name().equals(name)).findFirst().orElseThrow();
   }

   private List<String> names() {
      return panel.entries().stream().map(FileEntry::name).toList();
   }

   private Path path(String path) {
      return fs.getPath(path);
   }

   private void dir(String path) {
      try {
         Files.createDirectories(path(path));
      } catch (IOException e) {
         throw new UncheckedIOException(e);
      }
   }

   private void file(String path, int bytes) {
      try {
         Files.createDirectories(path(path).getParent());
         Files.write(path(path), new byte[bytes]);
      } catch (IOException e) {
         throw new UncheckedIOException(e);
      }
   }
}
