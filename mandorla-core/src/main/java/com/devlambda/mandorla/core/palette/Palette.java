package com.devlambda.mandorla.core.palette;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/// Searches all sources at once. Among equally good matches, earlier sources and earlier items come first.
public final class Palette {

   private static final int MOST_RESULTS = 50;

   private final List<PaletteSource> sources;

   public Palette(List<PaletteSource> sources) {
      this.sources = List.copyOf(sources);
   }

   public List<PaletteItem> search(String query) {
      if (query.isBlank()) {
         return sources.stream()
               .flatMap(s -> s.suggestions().stream())
               .toList();
      }
      Map<Match, List<PaletteItem>> found = new EnumMap<>(Match.class);
      for (Match match : Match.values()) {
         found.put(match, new ArrayList<>());
      }
      sources.stream()
            .flatMap(s -> s.items().stream())
            .forEach(i -> found.get(match(query, i)).add(i));
      found.remove(Match.NONE);
      return found.values().stream()
            .flatMap(List::stream)
            .limit(MOST_RESULTS)
            .toList();
   }

   /// Words of the hint count too, which tells folders of the same name apart, but less than any match of the label.
   private static Match match(String query, PaletteItem item) {
      Match label = Match.of(query, item.label());
      if (label != Match.NONE) return label;
      boolean hinted = Match.of(query, item.hint() + " " + item.label()).compareTo(Match.WORD_START) <= 0;
      return hinted ? Match.SCATTERED : Match.NONE;
   }
}
