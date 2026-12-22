package com.devlambda.mandorla.core.stats;

import com.devlambda.mandorla.core.fs.FileEntry;
import com.devlambda.mandorla.core.stats.AgeDimension.Time;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DimensionTest {

   private static final Instant NOW = Instant.parse("2026-12-22T12:00:00Z");

   @Test
   void sizeHasASlotForFoldersAndAColumnPerStepOfItsScale() {
      SizeDimension size = new SizeDimension();
      assertEquals(23, size.columns());
      assertEquals(0, size.column(folder("/p/a")));
      assertEquals(1, size.column(file("/p/empty", 0)));
      assertEquals(1, size.column(file("/p/one", 1)));
      assertEquals(7, size.column(file("/p/kb", 1024)));
      assertEquals(22, size.column(file("/p/huge", 1L << 40)));
      assertTrue(size.column(file("/p/mb", 1 << 20)) < size.column(file("/p/gb", 1 << 30)));
   }

   @Test
   void sizeTellsItsRangesAsPeopleReadThem() {
      SizeDimension size = new SizeDimension();
      assertEquals("folders", size.describe(0, 0));
      assertTrue(size.describe(1, 3).startsWith("up to "), size.describe(1, 3));
      assertTrue(size.describe(20, 22).endsWith(" or more"), size.describe(20, 22));
      assertEquals("folders, " + size.describe(1, 2), size.describe(0, 2));
      String two = size.describe(Set.of(3, 4, 9));
      assertEquals(size.describe(3, 4) + " or " + size.describe(9, 9), two);
   }

   @Test
   void agePutsNowAtTheEndAndTheUnknownInItsSlot() {
      AgeDimension modified = new AgeDimension(Time.MODIFIED, NOW);
      AgeDimension created = new AgeDimension(Time.CREATED, NOW);
      assertEquals(22, modified.column(modifiedAgo(Duration.ZERO)));
      assertEquals(1, modified.column(modifiedAgo(Duration.ofDays(3650))));
      assertEquals(0, modified.column(modifiedAt(Instant.EPOCH)));
      assertEquals(0, created.column(modifiedAgo(Duration.ZERO)));
      int day = modified.column(modifiedAgo(Duration.ofDays(1)));
      int month = modified.column(modifiedAgo(Duration.ofDays(30)));
      assertTrue(month < day && day < 22, month + " " + day);
      assertEquals("modified ", modified.prefix());
      assertTrue(modified.describe(5, 10).endsWith(" ago"), modified.describe(5, 10));
   }

   @Test
   void typeKeepsTheEightCommonestExtensionsAndGathersTheRest() {
      List<FileEntry> entries = new ArrayList<>();
      entries.add(folder("/p/d"));
      entries.add(file("/p/README", 1));
      for (int i = 0; i < 10; i++) {
         for (int n = 0; n <= i; n++) {
            entries.add(file("/p/f" + i + "_" + n + ".e" + i, 1));
         }
      }
      TypeDimension type = TypeDimension.of(entries);
      assertEquals(List.of("Folders", ".e9", ".e8", ".e7", ".e6", ".e5", ".e4", ".e3", ".e2", "No ext", "Other"),
            type.labels());
      assertEquals(0, type.column(folder("/p/x")));
      assertEquals(1, type.column(file("/p/X.E9", 1)));
      assertEquals(9, type.column(file("/p/.gitignore", 1)));
      assertEquals(10, type.column(file("/p/a.e0", 1)));
      assertEquals(".e9 .e8", type.describe(Set.of(1, 2)));
   }

   @Test
   void extensionsAreLowerCaseAndNeverTheWholeName() {
      assertEquals("jpg", TypeDimension.extension("Photo.JPG"));
      assertEquals("gz", TypeDimension.extension("a.tar.gz"));
      assertEquals("", TypeDimension.extension(".bashrc"));
      assertEquals("", TypeDimension.extension("trailing."));
      assertEquals("", TypeDimension.extension("Makefile"));
   }

   @Test
   void depthCountsFoldersBelowTheRoot() {
      DepthDimension depth = new DepthDimension(Path.of("/p"));
      assertEquals(0, depth.column(file("/p/a", 1)));
      assertEquals(2, depth.column(file("/p/x/y/a", 1)));
      assertEquals(5, depth.column(file("/p/1/2/3/4/5/6/7/a", 1)));
      assertEquals("≥ 5", depth.describe(5, 5));
      assertEquals("1 – 3", depth.describe(1, 3));
   }

   @Test
   void measuresReadAsPeopleSayThem() {
      assertEquals("512 B", Measures.size(512));
      assertEquals("2 KB", Measures.size(1536));
      assertEquals("1.5 MB", Measures.size(3 << 19));
      assertEquals("3 hours", Measures.age(Duration.ofHours(3)));
      assertEquals("2 weeks", Measures.age(Duration.ofDays(15)));
      assertEquals("1 item", Measures.count(1, "item"));
      assertEquals("4,120 items", Measures.count(4120, "item"));
   }

   private static FileEntry folder(String path) {
      Path p = Path.of(path);
      return new FileEntry(p, p.getFileName().toString(), true, false, 0, NOW, false);
   }

   private static FileEntry file(String path, long size) {
      Path p = Path.of(path);
      return new FileEntry(p, p.getFileName().toString(), false, false, size, NOW, false);
   }

   private static FileEntry modifiedAgo(Duration age) {
      return modifiedAt(NOW.minus(age));
   }

   private static FileEntry modifiedAt(Instant time) {
      return new FileEntry(Path.of("/p/f"), "f", false, false, 1, time, false, Optional.empty(), Optional.empty(),
            Optional.empty());
   }
}
