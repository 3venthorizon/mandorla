package com.devlambda.mandorla.ui;

import com.devlambda.mandorla.core.fs.UnixAttributes;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

public final class Formats {

   private static final DateTimeFormatter THIS_YEAR = DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH);
   private static final DateTimeFormatter OTHER_YEAR = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.ENGLISH);
   private static final DateTimeFormatter WITH_TIME = DateTimeFormatter.ofPattern("MMM d, yyyy  HH:mm", Locale.ENGLISH);
   private static final String[] UNITS = {"KB", "MB", "GB", "TB", "PB"};

   private Formats() {
   }

   public static String owner(UnixAttributes attributes) {
      return attributes.owner() + ":" + attributes.group();
   }

   public static String size(long bytes) {
      if (bytes < 1024) {
         return bytes + " B";
      }
      double value = bytes / 1024.0;
      int unit = 0;
      while (value >= 1024 && unit < UNITS.length - 1) {
         value /= 1024;
         unit++;
      }
      String number = unit == 0 || value >= 100 ? String.valueOf(Math.round(value))
            : String.format(Locale.ENGLISH, "%.1f", value);
      return number + " " + UNITS[unit];
   }

   public static String date(Instant instant) {
      ZonedDateTime time = instant.atZone(ZoneId.systemDefault());
      boolean thisYear = time.getYear() == ZonedDateTime.now().getYear();
      return (thisYear ? THIS_YEAR : OTHER_YEAR).format(time);
   }

   public static String dateTime(Instant instant) {
      return WITH_TIME.format(instant.atZone(ZoneId.systemDefault()));
   }
}
