package com.devlambda.mandorla.core.stats;

import com.devlambda.mandorla.core.fs.FileEntry;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/// One chart: the column it counts each entry in. Columns are numbered from 0.
public interface Dimension {

   String id();

   String label();

   int columns();

   /// Whether each column is a point of its own, such as a type, rather than a stretch of a scale. On a scale,
   /// column 0 holds the entries without a value, such as folders on Size.
   boolean points();

   /// The column of `entry`, or -1 where it is not counted.
   int column(FileEntry entry);

   List<Tick> ticks();

   /// What the columns `from` to `to` stand for: `1 MB – 10 MB`, `.jpg .png`.
   String describe(int from, int to);

   /// What the picked columns stand for, one run of neighbours after the other.
   default String describe(Set<Integer> picked) {
      List<String> runs = new ArrayList<>();
      int from = -1;
      for (int column = 0; column <= columns(); column++) {
         boolean in = picked.contains(column) && column < columns();
         if (in && from < 0) from = column;
         if (!in && from >= 0) {
            runs.add(describe(from, column - 1));
            from = -1;
         }
      }
      return String.join(points() ? " " : " or ", runs);
   }

   /// What a filter puts before `describe`: `modified `.
   default String prefix() {
      return "";
   }

   /// `at` is counted in columns: 0.5 is the middle of the first.
   record Tick(double at, String label) {
   }
}
