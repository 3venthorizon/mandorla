package com.devlambda.mandorla.core.fs;

import java.nio.file.Path;
import java.time.Instant;
import java.util.Optional;

/// A snapshot of one directory entry, read once per listing so that sorting and rendering never touch the disk.
/// `directory` follows links; `link` says whether the entry itself is one.
/// `unix` is empty where the file system has no such attributes; of a link, they are its own.
/// `created` and `accessed` are empty where the file system does not tell them.
public record FileEntry(Path path, String name, boolean directory, boolean link, long size, Instant modified,
      boolean hidden, Optional<UnixAttributes> unix, Optional<Instant> created, Optional<Instant> accessed) {

   public FileEntry(Path path, String name, boolean directory, boolean link, long size, Instant modified,
         boolean hidden, Optional<UnixAttributes> unix) {
      this(path, name, directory, link, size, modified, hidden, unix, Optional.empty(), Optional.empty());
   }

   public FileEntry(Path path, String name, boolean directory, boolean link, long size, Instant modified,
         boolean hidden) {
      this(path, name, directory, link, size, modified, hidden, Optional.empty());
   }
}
