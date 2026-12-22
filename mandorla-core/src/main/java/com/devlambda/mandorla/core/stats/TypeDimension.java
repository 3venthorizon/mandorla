package com.devlambda.mandorla.core.stats;

import com.devlambda.mandorla.core.fs.FileEntry;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.IntStream;

/// Folders, the most common extensions, files without one, and the other extensions together.
final class TypeDimension implements Dimension {

   static final String FOLDERS = "Folders";
   static final String NONE = "No ext";
   static final String OTHER = "Other";
   private static final int TOP = 8;

   private final List<String> labels;
   private final Map<String, Integer> columns = new HashMap<>();
   private final int none;
   private final int other;

   private TypeDimension(List<String> labels) {
      this.labels = labels;
      for (int i = 0; i < labels.size(); i++) {
         columns.put(labels.get(i), i);
      }
      none = labels.indexOf(NONE);
      other = labels.indexOf(OTHER);
   }

   /// Chooses the extensions from all of `entries`, so that they do not change while brushes change.
   static TypeDimension of(List<FileEntry> entries) {
      Map<String, Integer> counts = new HashMap<>();
      boolean none = false;
      for (FileEntry entry : entries) {
         if (entry.directory()) continue;
         String extension = extension(entry.name());
         if (extension.isEmpty()) none = true;
         else counts.merge(extension, 1, Integer::sum);
      }
      List<String> labels = new ArrayList<>();
      labels.add(FOLDERS);
      counts.entrySet().stream()
            .sorted(Map.Entry.<String, Integer>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()))
            .limit(TOP)
            .forEach(e -> labels.add("." + e.getKey()));
      if (none) labels.add(NONE);
      if (counts.size() > TOP) labels.add(OTHER);
      return new TypeDimension(List.copyOf(labels));
   }

   /// Lower case, without the dot; empty for `README` and `.gitignore`.
   static String extension(String name) {
      int dot = name.lastIndexOf('.');
      return dot > 0 && dot < name.length() - 1 ? name.substring(dot + 1).toLowerCase(Locale.ROOT) : "";
   }

   List<String> labels() {
      return labels;
   }

   @Override
   public String id() {
      return "type";
   }

   @Override
   public String label() {
      return "Type";
   }

   @Override
   public int columns() {
      return labels.size();
   }

   @Override
   public boolean points() {
      return true;
   }

   @Override
   public int column(FileEntry entry) {
      if (entry.directory()) return 0;
      String extension = extension(entry.name());
      if (extension.isEmpty()) return none;
      return columns.getOrDefault("." + extension, other);
   }

   @Override
   public List<Tick> ticks() {
      return IntStream.range(0, labels.size()).mapToObj(i -> new Tick(i + 0.5, labels.get(i))).toList();
   }

   @Override
   public String describe(int from, int to) {
      return String.join(" ", labels.subList(from, to + 1).stream().map(l -> l.toLowerCase(Locale.ROOT)).toList());
   }
}
