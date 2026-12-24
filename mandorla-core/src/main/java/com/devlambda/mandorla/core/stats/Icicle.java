package com.devlambda.mandorla.core.stats;

import com.devlambda.mandorla.core.fs.FileEntry;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/// A folder and two levels of folders below it, each sized by what it holds, as in d3's partition. `without` names
/// the folders of the first level that hold nothing of what is counted.
public record Icicle(Block root, List<String> without) {

   private static final int LEVELS = 2;

   /// Of `counted`, the entries below `root`. `folders` are all folders known below it, so that those with nothing
   /// counted can be named.
   public static Icicle of(Path root, Collection<FileEntry> counted, Collection<Path> folders, boolean bySize) {
      Tally top = new Tally(root);
      // Folders counted with none of their files, as when only folders are kept, count with all they hold.
      Set<Path> holding = new HashSet<>();
      for (FileEntry entry : counted) {
         if (entry.directory()) continue;
         Path folder = entry.path().getParent();
         while (folder != null && !folder.equals(root) && holding.add(folder)) {
            folder = folder.getParent();
         }
      }
      Set<Path> whole = new HashSet<>();
      counted.stream()
            .filter(e -> e.directory() && !holding.contains(e.path()))
            .forEach(e -> whole.add(e.path()));
      for (FileEntry entry : counted) {
         if (!entry.path().startsWith(root) || entry.path().equals(root)) continue;
         Path relative = root.relativize(entry.path());
         int names = relative.getNameCount();
         boolean file = !entry.directory();
         long own = !file && whole.contains(entry.path()) ? entry.size() : 0;
         // Into the folders above it, only if none of them counts with all it holds already.
         long size = 0;
         if (file) size = entry.size();
         else if (!inside(entry.path(), whole, root)) size = own;
         Tally at = top;
         at.add(size, true, file && names == 1);
         for (int level = 0; level < Math.min(LEVELS, names - 1); level++) {
            at = at.child(at.path.resolve(relative.getName(level).toString()));
            at.add(size, true, file && names == level + 2);
         }
         if (names <= LEVELS && own > 0) at.child(entry.path()).add(own, false, false);
      }
      TreeSet<String> without = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
      for (Path folder : folders) {
         Path parent = folder.getParent();
         if (root.equals(parent) && !top.children.containsKey(folder)) without.add(folder.getFileName().toString());
      }
      return new Icicle(top.block(bySize), List.copyOf(without));
   }

   /// Whether a folder of `folders` below `root` holds `path`.
   private static boolean inside(Path path, Set<Path> folders, Path root) {
      for (Path folder = path.getParent(); folder != null && !folder.equals(root); folder = folder.getParent()) {
         if (folders.contains(folder)) return true;
      }
      return false;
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

      /// `item` false adds only bytes, of a folder that is counted as this block.
      void add(long size, boolean item, boolean own) {
         if (item) items++;
         bytes += size;
         if (own) {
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
