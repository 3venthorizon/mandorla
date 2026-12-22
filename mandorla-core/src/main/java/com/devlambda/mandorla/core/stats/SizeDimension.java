package com.devlambda.mandorla.core.stats;

import com.devlambda.mandorla.core.fs.FileEntry;

import java.util.List;
import java.util.OptionalDouble;

/// The size of files, from 1 B to 16 GB in powers of two, so that each step is as many times larger as the last.
/// Folders have no size of their own, unless `foldersSized`: then they have that of all the files below them.
final class SizeDimension extends ScaleDimension {

   private static final int POWERS = 34;

   private final boolean foldersSized;

   SizeDimension() {
      this(false);
   }

   SizeDimension(boolean foldersSized) {
      this.foldersSized = foldersSized;
   }

   @Override
   public String id() {
      return "size";
   }

   @Override
   public String label() {
      return "Size";
   }

   @Override
   OptionalDouble position(FileEntry entry) {
      if (entry.directory() && !foldersSized) return OptionalDouble.empty();
      return OptionalDouble.of(Math.log(Math.max(1, entry.size())) / Math.log(2) / POWERS);
   }

   @Override
   String range(double from, double to) {
      if (to >= 1) return Measures.size(bytes(from)) + " or more";
      if (from <= 0) return "up to " + Measures.size(bytes(to));
      return Measures.size(bytes(from)) + " – " + Measures.size(bytes(to));
   }

   @Override
   String none() {
      return "folders";
   }

   @Override
   public List<Tick> ticks() {
      return List.of(new Tick(0.5, "–"), tick(0, "0 B"), tick(10.0 / POWERS, "1 KB"), tick(20.0 / POWERS, "1 MB"),
            tick(30.0 / POWERS, "1 GB"));
   }

   private static long bytes(double position) {
      return Math.round(Math.pow(2, position * POWERS));
   }
}
