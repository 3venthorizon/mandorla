package com.devlambda.mandorla.core.panel;

import java.util.Comparator;

/// Case-insensitive order in which digit runs compare by value, so `file2` sorts before `file10`.
public final class NaturalOrder implements Comparator<String> {

   public static final NaturalOrder INSTANCE = new NaturalOrder();

   private NaturalOrder() {
   }

   @Override
   public int compare(String a, String b) {
      int i = 0;
      int j = 0;
      while (i < a.length() && j < b.length()) {
         char ca = a.charAt(i);
         char cb = b.charAt(j);
         if (Character.isDigit(ca) && Character.isDigit(cb)) {
            int endA = digitsEnd(a, i);
            int endB = digitsEnd(b, j);
            int result = compareNumbers(a.substring(i, endA), b.substring(j, endB));
            if (result != 0) {
               return result;
            }
            i = endA;
            j = endB;
         } else {
            int result = Character.compare(Character.toLowerCase(ca), Character.toLowerCase(cb));
            if (result != 0) {
               return result;
            }
            i++;
            j++;
         }
      }
      int lengths = Integer.compare(a.length() - i, b.length() - j);
      return lengths != 0 ? lengths : a.compareTo(b);
   }

   private static int digitsEnd(String s, int start) {
      int end = start;
      while (end < s.length() && Character.isDigit(s.charAt(end))) end++;
      return end;
   }

   private static int compareNumbers(String a, String b) {
      String x = a.replaceFirst("^0+(?=.)", "");
      String y = b.replaceFirst("^0+(?=.)", "");
      int result = Integer.compare(x.length(), y.length());
      return result != 0 ? result : x.compareTo(y);
   }
}
