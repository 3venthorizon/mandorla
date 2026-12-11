package com.devlambda.mandorla.ui;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import com.devlambda.mandorla.core.fs.FsEntry;

/**
 * Text shown in the file table columns.
 */
final class EntryFormat {

   private static final String DIRECTORY_SIZE = "<DIR>";
   private static final String[] UNITS = {"KB", "MB", "GB", "TB", "PB"};
   private static final DateTimeFormatter MODIFIED = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

   private EntryFormat() {
   }

   static String size(FsEntry entry) {
      return entry.isDirectory() ? DIRECTORY_SIZE : size(entry.size());
   }

   /** Binary units with one decimal from 1 KB up ("1.5 KB"); exact byte counts below that ("512 B"). */
   static String size(long bytes) {
      if (bytes < 1024) {
         return bytes + " B";
      }

      double value = bytes;
      int unit = -1;

      while (value >= 1024 && unit < UNITS.length - 1) {
         value /= 1024;
         unit++;
      }

      return String.format(Locale.ROOT, "%.1f %s", value, UNITS[unit]);
   }

   static String modified(Instant instant) {
      return modified(instant, ZoneId.systemDefault());
   }

   static String modified(Instant instant, ZoneId zone) {
      return MODIFIED.format(instant.atZone(zone));
   }
}
