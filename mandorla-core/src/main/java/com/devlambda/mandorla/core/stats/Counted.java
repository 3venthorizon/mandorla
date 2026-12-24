package com.devlambda.mandorla.core.stats;

import com.devlambda.mandorla.core.fs.FileEntry;
import com.devlambda.mandorla.core.fs.FileKind;
import com.devlambda.mandorla.core.stats.AgeDimension.Time;

import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/// What one calculation of the statistics found. It works on snapshots only, so it can run on any thread.
/// `counts` are per dimension id, `passed` compares by identity, and `icicle` is null without subfolders.
record Counted(Base base, Choices choices, Map<String, int[]> counts, Set<FileEntry> passed, Icicle icicle) {

   /// `icicleOf` is the folder to draw as an icicle, or null for none.
   static Counted of(Base base, Choices choices, Path icicleOf) {
      List<Dimension> dimensions = base.dimensions;
      int[][] columns = base.columns;
      int size = dimensions.size();
      boolean[][] allowed = new boolean[size][];
      int[][] next = new int[size][];
      for (int d = 0; d < size; d++) {
         Dimension dimension = dimensions.get(d);
         next[d] = new int[dimension.columns()];
         Set<Integer> picked = choices.picks.getOrDefault(dimension.id(), Set.of());
         if (picked.isEmpty()) continue;
         allowed[d] = new boolean[dimension.columns()];
         for (int column : picked) {
            if (column >= 0 && column < dimension.columns()) allowed[d][column] = true;
         }
      }
      Predicate<FileEntry> boxes = choices.boxes();
      Set<FileEntry> passed = Collections.newSetFromMap(new IdentityHashMap<>());
      List<FileEntry> forIcicle = new ArrayList<>();
      for (int i = 0; i < base.entries.size(); i++) {
         FileEntry entry = base.entries.get(i);
         if (!boxes.test(entry)) continue;
         int failed = -1;
         int failures = 0;
         for (int d = 0; d < size && failures < 2; d++) {
            int column = columns[d][i];
            if (column < 0 || allowed[d] != null && !allowed[d][column]) {
               failed = d;
               failures++;
            }
         }
         boolean inFolder = choices.inFolders(entry);
         if (!inFolder) failures++;
         if (failures == 0) {
            passed.add(entry);
            forIcicle.add(entry);
            for (int d = 0; d < size; d++) {
               if (columns[d][i] >= 0) next[d][columns[d][i]]++;
            }
         } else if (failures == 1 && inFolder) {
            int column = columns[failed][i];
            if (column >= 0) next[failed][column]++;
         } else if (failures == 1) {
            forIcicle.add(entry);
         }
      }
      Map<String, int[]> counts = new HashMap<>();
      for (int d = 0; d < size; d++) {
         counts.put(dimensions.get(d).id(), next[d]);
      }
      Icicle icicle = icicleOf == null ? null : Icicle.of(icicleOf, forIcicle, base.folders, choices.bySize);
      return new Counted(base, choices, counts, passed, icicle);
   }

   /// The entries that are counted, before any filter, with the column of each in every dimension.
   record Base(List<FileEntry> entries, long bytes, List<Path> folders, List<Dimension> dimensions,
         List<String> typeLabels, int[][] columns) {

      static final Base EMPTY = new Base(List.of(), 0, List.of(), List.of(), List.of(), new int[0][]);

      /// `below` is the folder whose subfolders are taken in, or null where only its own entries are.
      static Base of(List<FileEntry> source, boolean hidden, Path below, Instant now) {
         boolean deep = below != null;
         List<FileEntry> entries = source;
         if (!hidden) {
            entries = source.stream()
                  .filter(e -> !e.hidden())
                  .toList();
         }
         if (deep) entries = sized(entries, below);
         long bytes = entries.stream()
               .filter(e -> !e.directory())
               .mapToLong(FileEntry::size)
               .sum();
         List<Path> folders = entries.stream()
               .filter(FileEntry::directory)
               .map(FileEntry::path)
               .toList();
         TypeDimension type = TypeDimension.of(entries);
         List<Dimension> dimensions = new ArrayList<>(List.of(new SizeDimension(deep), type,
               new AgeDimension(Time.MODIFIED, now), new AgeDimension(Time.CREATED, now),
               new AgeDimension(Time.ACCESSED, now)));
         if (deep) dimensions.add(new DepthDimension(below));
         int[][] columns = new int[dimensions.size()][];
         for (int d = 0; d < columns.length; d++) {
            Dimension dimension = dimensions.get(d);
            int[] of = new int[entries.size()];
            for (int i = 0; i < of.length; i++) {
               of[i] = dimension.column(entries.get(i));
            }
            columns[d] = of;
         }
         return new Base(entries, bytes, folders, List.copyOf(dimensions), type.labels(), columns);
      }

      Base ordered(List<String> ids) {
         List<Dimension> next = dimensions.stream()
               .sorted((a, b) -> ids.indexOf(a.id()) - ids.indexOf(b.id()))
               .toList();
         int[][] moved = new int[columns.length][];
         for (int d = 0; d < moved.length; d++) {
            moved[d] = columns[dimensions.indexOf(next.get(d))];
         }
         return new Base(entries, bytes, folders, next, typeLabels, moved);
      }

      /// With the same charts but nothing in them.
      Base emptied() {
         return new Base(List.of(), 0, List.of(), dimensions, typeLabels, new int[columns.length][0]);
      }

      /// `entries` with each folder as large as all the files of `entries` below it, as they are counted.
      private static List<FileEntry> sized(List<FileEntry> entries, Path root) {
         Map<Path, Long> totals = new HashMap<>();
         for (FileEntry entry : entries) {
            if (entry.directory()) continue;
            for (Path folder = entry.path().getParent(); folder != null && !folder.equals(root);
                  folder = folder.getParent()) {
               totals.merge(folder, entry.size(), Long::sum);
            }
         }
         List<FileEntry> sized = new ArrayList<>(entries.size());
         for (FileEntry e : entries) {
            if (!e.directory()) {
               sized.add(e);
               continue;
            }
            long total = totals.getOrDefault(e.path(), 0L);
            sized.add(new FileEntry(e.path(), e.name(), true, e.link(), total, e.modified(), e.hidden(), e.unix(),
                  e.created(), e.accessed()));
         }
         return sized;
      }
   }

   /// What the user chose, as it was when the calculation started.
   record Choices(String name, String extensions, Map<String, Set<Integer>> picks, Set<Path> folders,
         boolean bySize) {

      Choices {
         picks = Map.copyOf(picks);
         folders = Set.copyOf(folders);
      }

      Choices withTypes(List<String> were, List<String> are) {
         return new Choices(name, extensions, remapped(picks, were, are), folders, bySize);
      }

      /// Types are chosen anew from what is counted: picks follow their label.
      static Map<String, Set<Integer>> remapped(Map<String, Set<Integer>> picks, List<String> were,
            List<String> are) {
         Map<String, Set<Integer>> next = new HashMap<>(picks);
         Set<Integer> types = new HashSet<>();
         picks.getOrDefault("type", Set.of()).stream()
               .filter(i -> i < were.size())
               .map(were::get)
               .map(are::indexOf)
               .filter(i -> i >= 0)
               .forEach(types::add);
         if (types.isEmpty()) next.remove("type");
         else next.put("type", Set.copyOf(types));
         return next;
      }

      String describe(List<Dimension> dimensions, Path location, boolean deep) {
         List<String> parts = new ArrayList<>();
         if (!name.isBlank()) parts.add("\"" + name.strip() + "\"");
         List<String> wanted = wantedExtensions();
         if (!wanted.isEmpty()) parts.add("." + String.join(" .", wanted));
         for (Dimension dimension : dimensions) {
            Set<Integer> picked = picks.getOrDefault(dimension.id(), Set.of());
            if (!picked.isEmpty()) parts.add(dimension.prefix() + dimension.describe(picked));
         }
         if (!folders.isEmpty()) {
            List<String> names = folders.stream()
                  .map(f -> location.relativize(f).toString())
                  .sorted()
                  .toList();
            parts.add("in " + String.join(", ", names));
         }
         if (deep) parts.add("with subfolders");
         return String.join(" · ", parts);
      }

      private boolean inFolders(FileEntry entry) {
         if (folders.isEmpty()) return true;
         for (Path folder : folders) {
            if (entry.path().startsWith(folder) && !entry.path().equals(folder)) return true;
         }
         return false;
      }

      private Predicate<FileEntry> boxes() {
         Predicate<String> named = Statistics.named(name.strip());
         Set<String> wanted = Set.copyOf(wantedExtensions());
         if (wanted.isEmpty()) return e -> named.test(e.name());
         return e -> !e.directory() && wanted.contains(FileKind.extension(e.name())) && named.test(e.name());
      }

      private List<String> wantedExtensions() {
         return Arrays.stream(extensions.split("[\\s,;]+"))
               .map(e -> e.replaceFirst("^\\*?\\.+", "").toLowerCase(Locale.ROOT))
               .filter(e -> !e.isEmpty())
               .distinct()
               .toList();
      }
   }
}
