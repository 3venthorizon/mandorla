package com.devlambda.mandorla.core.stats;

import java.time.Duration;
import java.util.Locale;

/// Sizes and ages as people read them.
public final class Measures {

   private static final String[] UNITS = {"KB", "MB", "GB", "TB", "PB"};

   private Measures() {
   }

   public static String size(long bytes) {
      if (bytes < 1024) return bytes + " B";
      double value = bytes / 1024.0;
      int unit = 0;
      while (value >= 1024 && unit < UNITS.length - 1) {
         value /= 1024;
         unit++;
      }
      String number;
      if (unit == 0 || value >= 100) number = String.valueOf(Math.round(value));
      else number = String.format(Locale.ENGLISH, "%.1f", value);
      return number + " " + UNITS[unit];
   }

   /// `5 minutes`, `3 hours`, `2 days`, `3 weeks`, `4 months`, `2 years`.
   public static String age(Duration age) {
      long minutes = age.toMinutes();
      if (minutes < 60) return count(Math.max(1, minutes), "minute");
      long hours = age.toHours();
      if (hours < 48) return count(hours, "hour");
      long days = age.toDays();
      if (days < 14) return count(days, "day");
      if (days < 61) return count(Math.round(days / 7.0), "week");
      if (days < 730) return count(Math.round(days / 30.44), "month");
      return count(Math.round(days / 365.25), "year");
   }

   /// `1 item`, `4,120 items`.
   public static String count(long count, String noun) {
      return String.format(Locale.ENGLISH, "%,d %s", count, count == 1 ? noun : noun + "s");
   }
}
