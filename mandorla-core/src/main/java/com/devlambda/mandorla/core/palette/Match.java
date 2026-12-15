package com.devlambda.mandorla.core.palette;

import java.util.Arrays;
import java.util.Locale;

/// How well a text fits what was typed, best first.
enum Match {
   EXACT, START, WORD_START, INITIALS, INSIDE, SCATTERED, NONE;

   /// Several typed words may match in any order; the worst of them counts.
   static Match of(String query, String text) {
      String typed = query.strip().toLowerCase(Locale.ROOT);
      Match whole = ofWord(typed, text);
      if (whole.compareTo(INSIDE) <= 0 || typed.indexOf(' ') < 0) {
         return whole;
      }
      return Arrays.stream(typed.split("\\s+")).map(w -> ofWord(w, text)).max(Match::compareTo).orElse(NONE);
   }

   private static Match ofWord(String typed, String text) {
      if (startsAt(typed, text, 0)) {
         return typed.length() == text.length() ? EXACT : START;
      }
      boolean inside = false;
      for (int i = 1; i <= text.length() - typed.length(); i++) {
         boolean here = startsAt(typed, text, i);
         if (here && isWordStart(text, i)) {
            return WORD_START;
         }
         inside |= here;
      }
      if (inOrder(typed, text, true)) {
         return INITIALS;
      }
      if (inside) {
         return INSIDE;
      }
      return inOrder(typed, text, false) ? SCATTERED : NONE;
   }

   private static boolean startsAt(String typed, String text, int index) {
      return text.regionMatches(true, index, typed, 0, typed.length());
   }

   /// Whether the typed letters occur in this order, the first one at the start of a word: without that
   /// condition, two or three letters would match nearly every file.
   private static boolean inOrder(String typed, String text, boolean initialsOnly) {
      int next = 0;
      for (int i = 0; i < text.length() && next < typed.length(); i++) {
         boolean eligible = next > 0 && !initialsOnly || isWordStart(text, i);
         if (eligible && Character.toLowerCase(text.charAt(i)) == typed.charAt(next)) {
            next++;
         }
      }
      return next == typed.length();
   }

   private static boolean isWordStart(String text, int index) {
      if (index == 0) {
         return true;
      }
      char c = text.charAt(index);
      char before = text.charAt(index - 1);
      boolean hump = Character.isUpperCase(c) && Character.isLowerCase(before);
      return Character.isLetterOrDigit(c) && (hump || !Character.isLetterOrDigit(before));
   }
}
