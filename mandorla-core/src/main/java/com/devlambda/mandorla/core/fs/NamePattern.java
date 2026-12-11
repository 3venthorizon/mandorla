package com.devlambda.mandorla.core.fs;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * File name filter with wildcards, as typed into the "select by pattern" prompts. {@code *} matches any run of
 * characters, {@code ?} one character; matching ignores case. Several patterns may be separated by semicolons,
 * commas or spaces ({@code *.txt;*.md}). {@code *.*} matches every name, with or without an extension.
 */
public final class NamePattern {

   private static final String SEPARATORS = "[;,\\s]+";

   private final List<Pattern> patterns;

   private NamePattern(List<Pattern> patterns) {
      this.patterns = patterns;
   }

   public static NamePattern parse(String text) {
      List<Pattern> patterns = new ArrayList<>();

      for (String part : text.trim().split(SEPARATORS)) {
         if (!part.isEmpty()) {
            patterns.add(compile(part));
         }
      }

      return new NamePattern(List.copyOf(patterns));
   }

   /** True if there is at least one pattern; a blank text parses to a pattern that matches nothing. */
   public boolean isEmpty() {
      return patterns.isEmpty();
   }

   public boolean matches(String name) {
      return patterns.stream().anyMatch(pattern -> pattern.matcher(name).matches());
   }

   private static Pattern compile(String wildcard) {
      String effective = "*.*".equals(wildcard) ? "*" : wildcard;
      StringBuilder regex = new StringBuilder();

      for (char c : effective.toCharArray()) {
         switch (c) {
            case '*' -> regex.append(".*");
            case '?' -> regex.append('.');
            default -> regex.append(Pattern.quote(String.valueOf(c)));
         }
      }

      return Pattern.compile(regex.toString(), Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
   }
}
