package com.devlambda.mandorla.core.fs;

import java.nio.file.Path;
import java.time.Instant;

/// A snapshot of one directory entry, read once per listing so that sorting and rendering never touch the disk.
/// `directory` follows links; `link` says whether the entry itself is one.
public record FileEntry(Path path, String name, boolean directory, boolean link, long size, Instant modified,
      boolean hidden) {
}
