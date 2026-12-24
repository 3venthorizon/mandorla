package com.devlambda.mandorla.core.stats;

import com.devlambda.mandorla.core.fs.FileEntry;

import java.nio.file.Path;
import java.util.List;
import java.util.stream.IntStream;

/// How many folders down from `root` an entry lies: 0 for those in `root` itself.
final class DepthDimension implements Dimension {

   private static final int DEEPEST = 5;

   private final Path root;

   DepthDimension(Path root) {
      this.root = root;
   }

   @Override
   public String id() {
      return "depth";
   }

   @Override
   public String label() {
      return "Depth";
   }

   @Override
   public String prefix() {
      return "depth ";
   }

   @Override
   public int columns() {
      return DEEPEST + 1;
   }

   @Override
   public boolean points() {
      return true;
   }

   @Override
   public int column(FileEntry entry) {
      if (!entry.path().startsWith(root)) return -1;
      return Math.min(DEEPEST, root.relativize(entry.path()).getNameCount() - 1);
   }

   @Override
   public List<Tick> ticks() {
      return IntStream.rangeClosed(0, DEEPEST)
            .mapToObj(i -> new Tick(i + 0.5, depth(i)))
            .toList();
   }

   @Override
   public String describe(int from, int to) {
      return from == to ? depth(from) : depth(from) + " – " + depth(to);
   }

   private static String depth(int depth) {
      return depth == DEEPEST ? "≥ " + DEEPEST : String.valueOf(depth);
   }
}
