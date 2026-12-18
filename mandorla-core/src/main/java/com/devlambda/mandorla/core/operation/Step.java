package com.devlambda.mandorla.core.operation;

import com.devlambda.mandorla.core.fs.DosFlag;
import com.devlambda.mandorla.core.fs.UnixAttributes;

import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.FileTime;

/// One thing a job really did. Taking a job's steps back in reverse order undoes it.
sealed interface Step {

   /// `copied` is the number of bytes that had to travel to another volume, 0 when renaming was enough.
   /// `replaced` means that another file was at `to` and is lost.
   record Moved(Path from, Path to, long copied, boolean replaced) implements Step {
   }

   /// `size` and `modified` are those of the finished copy, and tell whether it was changed afterwards.
   record Copied(Path from, Path to, long size, FileTime modified, boolean replaced) implements Step {
   }

   record Created(Path folder) implements Step {
   }

   /// The contents of `folder` are about to move out one by one. `twin` carries the same attributes.
   record Emptying(Path folder, Path twin, BasicFileAttributes attributes) implements Step {
   }

   record Changed(Path path, UnixAttributes before, UnixAttributes after) implements Step {
   }

   /// `flag` was turned `on`, or off.
   record Flagged(Path path, DosFlag flag, boolean on) implements Step {
   }

   /// `after` is what the file system kept, which may be rounded.
   record Retimed(Path path, FileTime before, FileTime after) implements Step {
   }

   /// An original folder is gone because all its contents moved.
   record Removed(Path folder) implements Step {
   }
}
