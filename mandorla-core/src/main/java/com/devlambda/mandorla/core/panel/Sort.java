package com.devlambda.mandorla.core.panel;

import com.devlambda.mandorla.core.fs.FileEntry;

import java.util.Comparator;

/// Folders always come first, whatever the key and direction.
public record Sort(Key key, boolean ascending) {

   public static final Sort DEFAULT = new Sort(Key.NAME, true);

   public enum Key { NAME, SIZE, MODIFIED }

   public Comparator<FileEntry> comparator() {
      Comparator<FileEntry> byName = Comparator.comparing(FileEntry::name, NaturalOrder.INSTANCE);
      Comparator<FileEntry> byKey = switch (key) {
         case NAME -> byName;
         case SIZE -> Comparator.comparingLong(FileEntry::size).thenComparing(byName);
         case MODIFIED -> Comparator.comparing(FileEntry::modified).thenComparing(byName);
      };
      Comparator<FileEntry> directed = ascending ? byKey : byKey.reversed();
      return Comparator.comparing((FileEntry e) -> !e.directory()).thenComparing(directed);
   }

   /// Clicking the current key flips the direction; another key starts ascending.
   public Sort toggled(Key next) {
      return next == key ? new Sort(key, !ascending) : new Sort(next, true);
   }
}
