package com.devlambda.mandorla.core.fs;

import java.util.Comparator;

/**
 * Comparators for panel contents. Directories always sort before other entries, whatever the direction; names use
 * case-insensitive natural order ("file2" before "file10").
 */
public final class EntryOrder {

   private static final Comparator<FsEntry> DIRECTORIES_FIRST = Comparator.comparing(
         (FsEntry entry) -> !entry.isDirectory());

   private EntryOrder() {
   }

   public static Comparator<FsEntry> of(SortKey key, boolean ascending) {
      Comparator<FsEntry> primary = switch (key) {
         case NAME -> byName();
         case EXTENSION -> Comparator.comparing(FsEntry::extension, EntryOrder::compareNatural).thenComparing(byName());
         case SIZE -> Comparator.comparingLong(FsEntry::size).thenComparing(byName());
         case MODIFIED -> Comparator.comparing(FsEntry::modified).thenComparing(byName());
      };

      return DIRECTORIES_FIRST.thenComparing(ascending ? primary : primary.reversed());
   }

   /**
    * Case-insensitive comparison in which runs of digits compare by numeric value. Ties fall back to a plain string
    * comparison so the order is total and stable.
    */
   public static int compareNatural(String left, String right) {
      int i = 0;
      int j = 0;

      while (i < left.length() && j < right.length()) {
         char a = left.charAt(i);
         char b = right.charAt(j);
         int result;

         if (Character.isDigit(a) && Character.isDigit(b)) {
            int endLeft = digitRunEnd(left, i);
            int endRight = digitRunEnd(right, j);
            result = compareNumbers(left.substring(i, endLeft), right.substring(j, endRight));
            i = endLeft;
            j = endRight;
         } else {
            result = Character.compare(Character.toLowerCase(a), Character.toLowerCase(b));
            i++;
            j++;
         }

         if (result != 0) {
            return result;
         }
      }

      int remaining = Integer.compare(left.length() - i, right.length() - j);

      return remaining != 0 ? remaining : left.compareTo(right);
   }

   private static Comparator<FsEntry> byName() {
      return Comparator.comparing(FsEntry::name, EntryOrder::compareNatural);
   }

   private static int digitRunEnd(String text, int start) {
      int end = start;

      while (end < text.length() && Character.isDigit(text.charAt(end))) {
         end++;
      }

      return end;
   }

   private static int compareNumbers(String left, String right) {
      String a = stripLeadingZeros(left);
      String b = stripLeadingZeros(right);
      int byLength = Integer.compare(a.length(), b.length());

      return byLength != 0 ? byLength : a.compareTo(b);
   }

   private static String stripLeadingZeros(String digits) {
      int start = 0;

      while (start < digits.length() - 1 && digits.charAt(start) == '0') {
         start++;
      }

      return digits.substring(start);
   }
}
