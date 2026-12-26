package com.devlambda.mandorla.ftp;

import com.devlambda.mandorla.core.fs.UnixAttributes;

import java.time.Instant;
import java.util.Optional;

/// What a listing tells about one file. `exact`: the time is right to the second, not just to the minute or day.
record Entry(String name, Kind kind, long size, Instant modified, boolean exact, Optional<UnixAttributes> unix,
      Optional<String> link) {

   static Entry folder(String name) {
      return new Entry(name, Kind.FOLDER, 0, Instant.EPOCH, true, Optional.empty(), Optional.empty());
   }

   Entry named(String other) {
      return new Entry(other, kind, size, modified, exact, unix, link);
   }

   Entry modified(Instant time) {
      return new Entry(name, kind, size, time, true, unix, link);
   }

   enum Kind {
      FILE,
      FOLDER,
      LINK,
      /// Called a folder by the server, but it may be a link to one. What is in it must not be deleted with it.
      FOLDER_OR_LINK,
      OTHER
   }
}
