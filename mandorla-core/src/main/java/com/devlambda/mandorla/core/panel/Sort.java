package com.devlambda.mandorla.core.panel;

import com.devlambda.mandorla.core.fs.FileEntry;
import com.devlambda.mandorla.core.fs.UnixAttributes;

import java.util.Comparator;
import java.util.function.Function;

/// Folders always come first, whatever the key and direction.
public record Sort(Key key, boolean ascending) {

   public static final Sort DEFAULT = new Sort(Key.NAME, true);

   public enum Key { NAME, SIZE, MODIFIED, MODE, OWNER }

   public Comparator<FileEntry> comparator() {
      Comparator<FileEntry> byName = Comparator.comparing(FileEntry::name, NaturalOrder.INSTANCE);
      Comparator<FileEntry> byKey = switch (key) {
         case NAME -> byName;
         case SIZE -> Comparator.comparingLong(FileEntry::size).thenComparing(byName);
         case MODIFIED -> Comparator.comparing(FileEntry::modified).thenComparing(byName);
         case MODE -> Comparator.comparing(unix(UnixAttributes::symbolic)).thenComparing(byName);
         case OWNER -> Comparator.comparing(unix(UnixAttributes::owner)).thenComparing(unix(UnixAttributes::group))
               .thenComparing(byName);
      };
      Comparator<FileEntry> directed = ascending ? byKey : byKey.reversed();
      return Comparator.comparing((FileEntry e) -> !e.directory()).thenComparing(directed);
   }

   private static Function<FileEntry, String> unix(Function<UnixAttributes, String> value) {
      return e -> e.unix().map(value).orElse("");
   }

   /// Clicking the current key flips the direction; another key starts ascending.
   public Sort toggled(Key next) {
      return next == key ? new Sort(key, !ascending) : new Sort(next, true);
   }
}
