package com.devlambda.mandorla.core.fs;

import com.devlambda.mandorla.core.panel.Sort;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;

class UnixAttributesTest {

   @Test
   void modesReadAsInLs() {
      assertEquals("rwxr-xr-x", UnixAttributes.symbolic(0755));
      assertEquals("---------", UnixAttributes.symbolic(0));
      assertEquals("rwsr-sr-t", UnixAttributes.symbolic(07755));
      assertEquals("rwSr-Sr-T", UnixAttributes.symbolic(07644));
   }

   @Test
   void specialBitsGetAFourthDigitAndTheFileTypeIsDropped() {
      assertEquals("007", UnixAttributes.octal(7));
      assertEquals("1777", UnixAttributes.octal(01777));
      assertEquals("644", new UnixAttributes(0100644, "a", "b").octal());
   }

   @Test
   void entriesSortByModeAndOwner() {
      List<FileEntry> entries = List.of(entry("a", 0700, "zoe", "x"), entry("b", 0644, "amy", "y"),
            entry("c", 0644, "amy", "x"));
      assertEquals("bca", sorted(entries, Sort.Key.MODE));
      assertEquals("cba", sorted(entries, Sort.Key.OWNER));
      FileEntry plain = new FileEntry(Path.of("d"), "d", false, false, 0, Instant.EPOCH, false);
      assertEquals("dbca", sorted(
            Stream.concat(entries.stream(), Stream.of(plain))
                  .toList(), Sort.Key.MODE));
   }

   private static String sorted(List<FileEntry> entries, Sort.Key key) {
      return String.join("",
            entries.stream()
                  .sorted(new Sort(key, true).comparator())
                  .map(FileEntry::name)
                  .toList());
   }

   private static FileEntry entry(String name, int mode, String owner, String group) {
      return new FileEntry(Path.of(name), name, false, false, 0, Instant.EPOCH, false,
            Optional.of(new UnixAttributes(mode, owner, group)));
   }
}
