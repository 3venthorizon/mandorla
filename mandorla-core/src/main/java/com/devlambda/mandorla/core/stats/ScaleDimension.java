package com.devlambda.mandorla.core.stats;

import com.devlambda.mandorla.core.fs.FileEntry;

import java.util.ArrayList;
import java.util.List;
import java.util.OptionalDouble;

/// A dimension along a scale, cut into `STEPS` columns after column 0, which holds the entries without a value.
abstract sealed class ScaleDimension implements Dimension permits SizeDimension, AgeDimension {

   static final int STEPS = 22;

   /// Where `entry` lies on the scale, from 0 to 1.
   abstract OptionalDouble position(FileEntry entry);

   /// What the stretch from `from` to `to` of the scale stands for.
   abstract String range(double from, double to);

   /// What column 0 stands for: `folders`.
   abstract String none();

   @Override
   public final int columns() {
      return STEPS + 1;
   }

   @Override
   public final boolean points() {
      return false;
   }

   @Override
   public final int column(FileEntry entry) {
      OptionalDouble at = position(entry);
      if (at.isEmpty()) return 0;
      return 1 + Math.min(STEPS - 1, (int) Math.floor(Math.clamp(at.getAsDouble(), 0, 1) * STEPS));
   }

   @Override
   public final String describe(int from, int to) {
      List<String> parts = new ArrayList<>();
      if (from == 0) parts.add(none());
      if (to >= 1) parts.add(range((double) (Math.max(from, 1) - 1) / STEPS, (double) to / STEPS));
      return String.join(", ", parts);
   }

   /// A tick at `position` on the scale.
   static Tick tick(double position, String label) {
      return new Tick(1 + position * STEPS, label);
   }
}
