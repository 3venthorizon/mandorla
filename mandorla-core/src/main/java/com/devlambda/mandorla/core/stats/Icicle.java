package com.devlambda.mandorla.core.stats;

import com.devlambda.mandorla.core.fs.FileEntry;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/// A folder and two levels of folders below it, each sized by what it holds, as in d3's partition. `without` names
/// the folders of the first level that hold nothing of what is counted.
public record Icicle(Block root, List<String> without) {

   private static final int LEVELS = 2;

   /// Of `counted`, the entries below `root`. `folders` are all folders known below it, so that those with nothing
   /// counted can be named.
   public static Icicle of(Path root, Collection<FileEntry> counted, Collection<Path> folders, boolean bySize) {
      Tally top = new Tally(root);
      for (FileEntry entry : counted) {
         if (!entry.path().startsWith(root) || entry.path().equals(root)) continue;
         Path relative = root.relativize(entry.path());
         Tally at = top;
         at.add(entry, relative.getNameCount() == 1);
         for (int level = 0; level < Math.min(LEVELS, relative.getNameCount() - 1); level++) {
            at = at.child(at.path.resolve(relative.getName(level).toString()));
            at.add(entry, relative.getNameCount() == level + 2);
         }
      }
      TreeSet<String> without = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
      for (Path folder : folders) {
         Path parent = folder.getParent();
         if (root.equals(parent) && !top.children.containsKey(folder)) without.add(folder.getFileName().toString());
      }
      return new Icicle(top.block(bySize), List.copyOf(without));
   }

   /// `files` and `fileBytes` are of the files right in the folder, which are drawn as one block.
   public record Block(String name, Path path, long bytes, long items, long files, long fileBytes,
         List<Block> children) {

      public long value(boolean bySize) {
         return bySize ? bytes : items;
      }

      public long filesValue(boolean bySize) {
         return bySize ? fileBytes : files;
      }
   }

   private static final class Tally {

      private final Path path;
      private final Map<Path, Tally> children = new LinkedHashMap<>();
      private long bytes;
      private long items;
      private long files;
      private long fileBytes;

      Tally(Path path) {
         this.path = path;
      }

      Tally child(Path child) {
         return children.computeIfAbsent(child, Tally::new);
      }

      void add(FileEntry entry, boolean own) {
         long size = entry.directory() ? 0 : entry.size();
         items++;
         bytes += size;
         if (own && !entry.directory()) {
            files++;
            fileBytes += size;
         }
      }

      Block block(boolean bySize) {
         List<Block> blocks = new ArrayList<>();
         children.values().forEach(c -> blocks.add(c.block(bySize)));
         blocks.sort(Comparator.comparingLong((Block b) -> b.value(bySize)).reversed()
               .thenComparing(Block::name, String.CASE_INSENSITIVE_ORDER));
         String name = path.getFileName() == null ? path.toString() : path.getFileName().toString();
         return new Block(name, path, bytes, items, files, fileBytes, List.copyOf(blocks));
      }
   }
}
