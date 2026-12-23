package com.devlambda.mandorla.core.panel;

import com.devlambda.mandorla.core.fs.FileEntry;
import com.devlambda.mandorla.core.fs.FileKind;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.function.Function;

/// How a panel puts its entries under headers. Groups come in a fixed order, whatever the sort; the sort orders the
/// entries within each group.
public enum Grouping {
   NONE("No groups"),
   TYPE("Type"),
   SIZE("Size"),
   MODIFIED("Modified");

   private static final long KB = 1024;
   private static final long MB = 1024 * KB;
   private static final long GB = 1024 * MB;
   /// Explorer's sizes: tiny, small, medium, large and huge end at these.
   private static final long[] SIZE_LIMITS = {16 * KB, MB, 128 * MB, GB, 4 * GB};
   private static final String[] SIZE_LABELS = {
      "Tiny (under 16 KB)", "Small (16 KB – 1 MB)", "Medium (1 – 128 MB)", "Large (128 MB – 1 GB)",
      "Huge (1 – 4 GB)", "Gigantic (over 4 GB)",
   };

   private final String label;

   Grouping(String label) {
      this.label = label;
   }

   public String label() {
      return label;
   }

   /// The one after this, and after the last `NONE` again.
   public Grouping next() {
      return values()[(ordinal() + 1) % values().length];
   }

   /// The group of each entry, with dates as they are on `clock`'s day.
   public Function<FileEntry, Group> grouper(Clock clock) {
      return switch (this) {
         case NONE -> e -> Group.ALL;
         case TYPE -> Grouping::byType;
         case SIZE -> Grouping::bySize;
         case MODIFIED -> dates(LocalDate.now(clock), clock.getZone());
      };
   }

   private static Function<FileEntry, Group> dates(LocalDate today, ZoneId zone) {
      return e -> byDate(LocalDate.ofInstant(e.modified(), zone), today);
   }

   private static Group byType(FileEntry entry) {
      FileKind kind = FileKind.of(entry);
      return new Group(kind.ordinal(), kind.label());
   }

   private static Group bySize(FileEntry entry) {
      if (entry.directory()) return new Group(0, FileKind.FOLDER.label());
      if (entry.size() == 0) return new Group(1, "Empty");
      int step = 0;
      while (step < SIZE_LIMITS.length && entry.size() >= SIZE_LIMITS[step]) {
         step++;
      }
      return new Group(2 + step, SIZE_LABELS[step]);
   }

   /// Newest first, as Explorer has them; before this year, one group per year.
   private static Group byDate(LocalDate day, LocalDate today) {
      LocalDate week = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
      LocalDate month = today.withDayOfMonth(1);
      if (day.isAfter(today)) return new Group(0, "In the future");
      if (day.equals(today)) return new Group(1, "Today");
      if (day.equals(today.minusDays(1))) return new Group(2, "Yesterday");
      if (!day.isBefore(week)) return new Group(3, "Earlier this week");
      if (!day.isBefore(week.minusWeeks(1))) return new Group(4, "Last week");
      if (!day.isBefore(month)) return new Group(5, "Earlier this month");
      if (!day.isBefore(month.minusMonths(1))) return new Group(6, "Last month");
      if (day.getYear() == today.getYear()) return new Group(7, "Earlier this year");
      return new Group(8 + today.getYear() - day.getYear(), String.valueOf(day.getYear()));
   }

   /// `order` places the group among the others.
   public record Group(int order, String label) {

      static final Group ALL = new Group(0, "");
   }

   /// The entries from `start`, `count` of them, that are in one group.
   public record Run(String label, int start, int count) {
   }
}
