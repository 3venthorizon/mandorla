package com.devlambda.mandorla.core.properties;

import com.devlambda.mandorla.core.fs.DosFlag;
import com.devlambda.mandorla.core.fs.FileEntry;
import com.devlambda.mandorla.core.fs.UnixAttributes;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/// What the Properties pane shows of several marked entries. `size` counts the files only: what the folders
/// hold is counted by `FolderTotals`. `flags` is empty unless every entry has DOS attributes.
public record Summary(List<FileEntry> entries, int files, int folders, long size, Instant earliest, Instant latest,
      Map<DosFlag, Setting> flags, List<UnixAttributes> unix) {

   public Optional<Setting> flag(DosFlag flag) {
      return Optional.ofNullable(flags.get(flag));
   }

   public enum Setting {
      OFF,
      ON,
      /// Set on some of the entries only.
      MIXED
   }
}
