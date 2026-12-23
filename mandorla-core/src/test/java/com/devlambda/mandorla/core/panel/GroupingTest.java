package com.devlambda.mandorla.core.panel;

import com.devlambda.mandorla.core.fs.FileEntry;
import com.devlambda.mandorla.core.panel.Grouping.Group;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;

class GroupingTest {

   private static final ZoneId ZONE = ZoneId.of("Africa/Johannesburg");
   /// A Wednesday.
   private static final Clock CLOCK = Clock.fixed(at("2026-12-23T10:00"), ZONE);

   @Test
   void sizesFollowExplorer() {
      Function<FileEntry, Group> size = Grouping.SIZE.grouper(CLOCK);
      assertEquals("Folders", size.apply(folder("a")).label());
      assertEquals("Empty", size.apply(file("a.txt", 0)).label());
      assertEquals("Tiny (under 16 KB)", size.apply(file("a.txt", 16 * 1024 - 1)).label());
      assertEquals("Small (16 KB – 1 MB)", size.apply(file("a.txt", 16 * 1024)).label());
      assertEquals("Gigantic (over 4 GB)", size.apply(file("a.iso", 5L << 30)).label());
      assertEquals(7, size.apply(file("a.iso", 5L << 30)).order());
   }

   @Test
   void typesComeInTheOrderOfTheKinds() {
      Function<FileEntry, Group> type = Grouping.TYPE.grouper(CLOCK);
      assertEquals(new Group(0, "Folders"), type.apply(folder("photos.zip")));
      assertEquals("Pictures", type.apply(file("a.jpg", 1)).label());
      assertEquals("Other files", type.apply(file("Makefile", 1)).label());
   }

   @Test
   void datesAreGroupedAsTheCalendarHasThem() {
      assertEquals("In the future", modified("2026-12-24T00:00"));
      assertEquals("Today", modified("2026-12-23T00:00"));
      assertEquals("Yesterday", modified("2026-12-22T23:59"));
      assertEquals("Earlier this week", modified("2026-12-21T00:00"));
      assertEquals("Last week", modified("2026-12-20T23:59"));
      assertEquals("Last week", modified("2026-12-14T00:00"));
      assertEquals("Earlier this month", modified("2026-12-01T00:00"));
      assertEquals("Last month", modified("2026-11-01T00:00"));
      assertEquals("Earlier this year", modified("2026-01-01T00:00"));
      assertEquals("2025", modified("2025-12-31T23:59"));
      assertEquals("1970", Grouping.MODIFIED.grouper(CLOCK).apply(file("locked.sys", 0)).label());
   }

   @Test
   void olderYearsComeLater() {
      Function<FileEntry, Group> date = Grouping.MODIFIED.grouper(CLOCK);
      int lastYear = date.apply(file("a", 1, at("2025-06-01T00:00"))).order();
      int before = date.apply(file("a", 1, at("2024-06-01T00:00"))).order();
      assertEquals(lastYear + 1, before);
   }

   @Test
   void groupingsCycleBackToNone() {
      assertEquals(Grouping.TYPE, Grouping.NONE.next());
      assertEquals(Grouping.NONE, Grouping.MODIFIED.next());
   }

   private static String modified(String time) {
      return Grouping.MODIFIED.grouper(CLOCK).apply(file("a.txt", 1, at(time))).label();
   }

   private static Instant at(String local) {
      return LocalDateTime.parse(local).atZone(ZONE).toInstant();
   }

   private static FileEntry folder(String name) {
      return new FileEntry(Path.of(name), name, true, false, 0, Instant.EPOCH, false);
   }

   private static FileEntry file(String name, long size) {
      return file(name, size, Instant.EPOCH);
   }

   private static FileEntry file(String name, long size, Instant modified) {
      return new FileEntry(Path.of(name), name, false, false, size, modified, false);
   }
}
