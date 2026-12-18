package com.devlambda.mandorla.core.properties;

import com.devlambda.mandorla.core.properties.FolderTotals.Totals;
import com.google.common.jimfs.Configuration;
import com.google.common.jimfs.Jimfs;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.FileSystem;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CancellationException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class FolderTotalsTest {

   private final FileSystem fs = Jimfs.newFileSystem(Configuration.unix());
   private final List<Totals> reported = new ArrayList<>();

   @Test
   void countsWhatIsBelowWithoutFollowingLinks() throws IOException {
      Path folder = Files.createDirectories(fs.getPath("/d/sub/deeper"));
      Files.writeString(fs.getPath("/d/a"), "abc");
      Files.writeString(folder.resolve("b"), "12345");
      Path elsewhere = Files.createDirectories(fs.getPath("/e"));
      Files.writeString(elsewhere.resolve("big"), "x".repeat(1000));
      Files.createSymbolicLink(fs.getPath("/d/link"), elsewhere);

      Totals totals = FolderTotals.count(List.of(fs.getPath("/d")), () -> false, reported::add);
      assertEquals(3, totals.files());
      assertEquals(2, totals.folders());
      // The link counts with its own size, not with what it points to.
      assertEquals(8 + linkSize(), totals.bytes());
      assertEquals(totals, reported.getLast());
      assertEquals(true, totals.complete());
   }

   @Test
   void severalFoldersAddUp() throws IOException {
      Files.writeString(Files.createDirectories(fs.getPath("/x")).resolve("f"), "12");
      Files.writeString(Files.createDirectories(fs.getPath("/y")).resolve("g"), "345");
      Totals totals = FolderTotals.count(List.of(fs.getPath("/x"), fs.getPath("/y")), () -> false, reported::add);
      assertEquals(new Totals(2, 0, 5, 0, true), totals);
   }

   @Test
   void stopsWhenTold() throws IOException {
      Files.writeString(Files.createDirectories(fs.getPath("/x")).resolve("f"), "12");
      assertThrows(CancellationException.class,
            () -> FolderTotals.count(List.of(fs.getPath("/x")), () -> true, reported::add));
   }

   @Test
   void aMissingFolderCountsAsUnreadable() {
      Totals totals = FolderTotals.count(List.of(fs.getPath("/gone")), () -> false, reported::add);
      assertEquals(new Totals(0, 0, 0, 1, true), totals);
   }

   private long linkSize() throws IOException {
      return Files.readAttributes(fs.getPath("/d/link"), BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS).size();
   }
}
