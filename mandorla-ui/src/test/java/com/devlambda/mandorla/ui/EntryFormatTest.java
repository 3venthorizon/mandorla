package com.devlambda.mandorla.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Instant;
import java.time.ZoneId;

import org.junit.jupiter.api.Test;

class EntryFormatTest {

   @Test
   void smallSizesAreShownInBytes() {
      assertEquals("0 B", EntryFormat.size(0));
      assertEquals("1023 B", EntryFormat.size(1023));
   }

   @Test
   void largerSizesUseBinaryUnitsWithOneDecimal() {
      assertEquals("1.0 KB", EntryFormat.size(1024));
      assertEquals("1.5 KB", EntryFormat.size(1536));
      assertEquals("1.0 MB", EntryFormat.size(1024L * 1024));
      assertEquals("2.5 GB", EntryFormat.size(5L * 1024 * 1024 * 1024 / 2));
   }

   @Test
   void hugeSizesStayInTheLargestUnit() {
      assertEquals("1024.0 PB", EntryFormat.size(1L << 60));
   }

   @Test
   void modifiedUsesTheGivenZone() {
      Instant instant = Instant.parse("2026-12-11T10:05:00Z");

      assertEquals("2026-12-11 10:05", EntryFormat.modified(instant, ZoneId.of("UTC")));
      assertEquals("2026-12-11 12:05", EntryFormat.modified(instant, ZoneId.of("Africa/Johannesburg")));
   }
}
