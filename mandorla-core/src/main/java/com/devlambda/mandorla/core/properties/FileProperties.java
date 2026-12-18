package com.devlambda.mandorla.core.properties;

import com.devlambda.mandorla.core.fs.DosFlag;
import com.devlambda.mandorla.core.fs.FileEntry;
import com.devlambda.mandorla.core.fs.UnixAttributes;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/// What the Properties pane shows of one file. Each optional is empty where the file system does not tell.
/// `created` is left out where the system has no such time and gives the modified time instead.
/// `flags` are present only where there are DOS attributes and no Unix ones, as on Windows.
public record FileProperties(FileEntry entry, long size, Instant modified, Optional<Instant> created,
      Optional<Instant> accessed, Optional<Instant> changed, Optional<String> type, Optional<String> target,
      Optional<String> owner, Optional<UnixAttributes> unix, Optional<Set<DosFlag>> flags, List<Detail> details) {

   /// A low-level fact, such as the inode, shown as it is.
   public record Detail(String label, String value) {
   }
}
