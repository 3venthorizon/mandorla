package com.devlambda.mandorla.core.fs;

import java.util.Locale;
import java.util.Optional;

/// The archives that open like folders, known by the end of their name.
public enum ArchiveFormat {
   ZIP(".zip", ".jar"),
   SEVEN_Z(".7z"),
   TAR(".tar"),
   TAR_GZ(".tar.gz", ".tgz"),
   TAR_BZ2(".tar.bz2", ".tbz2", ".tbz"),
   TAR_XZ(".tar.xz", ".txz");

   private final String[] endings;

   ArchiveFormat(String... endings) {
      this.endings = endings;
   }

   public static Optional<ArchiveFormat> of(String name) {
      String lower = name.toLowerCase(Locale.ROOT);
      for (ArchiveFormat format : values()) {
         for (String ending : format.endings) {
            if (lower.length() > ending.length() && lower.endsWith(ending)) return Optional.of(format);
         }
      }
      return Optional.empty();
   }
}
