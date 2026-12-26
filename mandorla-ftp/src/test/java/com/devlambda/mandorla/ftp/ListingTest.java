package com.devlambda.mandorla.ftp;

import com.devlambda.mandorla.core.fs.UnixAttributes;
import com.devlambda.mandorla.ftp.Entry.Kind;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/// With lines as the servers send them.
class ListingTest {

   private static final List<String> NONE = List.of();

   @Test
   void vsftpd() {
      Map<String, Entry> entries = read(NONE, List.of(
            "drwxr-xr-x    2 1000     1000         4096 Mar 04  2021 .",
            "drwxr-xr-x    3 0        0            4096 Mar 04  2021 ..",
            "-rw-r--r--    1 1000     1000           12 Mar 04  2021 two  words.txt",
            "drwxrwsr-t    2 1000     33           4096 Mar 04  2021 shared",
            "lrwxrwxrwx    1 1000     1000            6 Mar 04  2021 link -> shared",
            "srwxr-xr-x    1 1000     1000            0 Mar 04  2021 socket"));
      assertEquals(Set.of("two  words.txt", "shared", "link", "socket"), entries.keySet());
      Entry file = entries.get("two  words.txt");
      assertEquals(new Entry("two  words.txt", Kind.FILE, 12, Instant.parse("2021-03-04T00:00:00Z"), false,
            Optional.of(new UnixAttributes(0644, "1000", "1000")), Optional.empty()), file);
      assertEquals(Optional.of(new UnixAttributes(03775, "1000", "33")), entries.get("shared").unix());
      assertEquals(Kind.LINK, entries.get("link").kind());
      assertEquals(Optional.of("shared"), entries.get("link").link());
      assertEquals(Kind.OTHER, entries.get("socket").kind());
   }

   @Test
   void theZoneOfTheServerIsTakenOut() {
      String line = "-rw-r--r-- 1 a b 1 Mar 04  2021 x";
      Entry entry = Listing.read(NONE, List.of(line), true, Duration.ofHours(2)).get("x");
      assertEquals(Instant.parse("2021-03-03T22:00:00Z"), entry.modified());
   }

   @Test
   void proftpdWithLinksShownInTheFacts() {
      String facts = "UNIX.group=1000;UNIX.groupname=amy;UNIX.mode=0755;UNIX.owner=1000;UNIX.ownername=amy;";
      Map<String, Entry> entries = read(List.of(
            "modify=20210304050607;perm=flcdmpe;type=cdir;unique=801U1;" + facts + " .",
            "modify=20210304050607;perm=flcdmpe;type=pdir;unique=801U2;" + facts + " ..",
            "modify=20210304050607;perm=adfrw;size=5;type=file;unique=801U3;" + facts + " a.txt",
            "modify=20210304050607;perm=adfrw;size=6;type=OS.unix=symlink;unique=801U4;" + facts + " link"),
            List.of("-rwxr-xr-x   1 amy      amy             5 Mar  4  2021 a.txt",
                  "lrwxrwxrwx   1 amy      amy             6 Mar  4  2021 link -> shared",
                  "lrwxrwxrwx   1 amy      amy             6 Mar  4  2021 dead -> nowhere"));
      assertEquals(new Entry("a.txt", Kind.FILE, 5, Instant.parse("2021-03-04T05:06:07Z"), true,
            Optional.of(new UnixAttributes(0755, "amy", "amy")), Optional.empty()), entries.get("a.txt"));
      assertEquals(Kind.LINK, entries.get("link").kind());
      assertEquals(Kind.LINK, entries.get("dead").kind());
      assertEquals(3, entries.size());
   }

   /// Deleting would otherwise go into the folder that the link leads to.
   @Test
   void aLinkShownAsAFolderIsALink() {
      List<String> mlsd = List.of("type=dir;modify=20210304050607;UNIX.mode=0755; link",
            "type=dir;modify=20210304050607;UNIX.mode=0755; folder");
      Map<String, Entry> entries = read(mlsd, List.of("lrwxrwxrwx 1 amy amy 6 Mar 4 2021 link -> shared",
            "drwxr-xr-x 1 amy amy 6 Mar 4 2021 folder"));
      assertEquals(Kind.LINK, entries.get("link").kind());
      assertEquals(Kind.FOLDER, entries.get("folder").kind());
      for (Entry entry : read(mlsd, NONE).values()) {
         assertEquals(Kind.FOLDER_OR_LINK, entry.kind());
         assertTrue(new FtpAttributes(null, entry).isOther());
      }
   }

   @Test
   void windows() {
      Map<String, Entry> shown = read(NONE, List.of("03-04-21  05:06AM       <DIR>          My Folder",
            "03-04-21  05:06PM                 1234 x.txt"));
      assertEquals(Kind.FOLDER, shown.get("My Folder").kind());
      assertEquals(1234, shown.get("x.txt").size());
      assertEquals(Instant.parse("2021-03-04T17:06:00Z"), shown.get("x.txt").modified());
      Map<String, Entry> exact = Listing.read(List.of("type=dir;modify=20210304050607.123; My Folder"), NONE, false,
            Duration.ZERO);
      assertEquals(Kind.FOLDER, exact.get("My Folder").kind());
      assertEquals(Instant.parse("2021-03-04T05:06:07Z"), exact.get("My Folder").modified());
   }

   @Test
   void nonsenseIsLeftOut() {
      assertEquals(Map.of(), read(List.of("", "nonsense", "type=file;size=x; a", "type=file; ../up", "type=file; "),
            List.of("total 8", "", "-rw-r--r-- 1 a b 1 Mar 04 2021 ../up")));
   }

   private static Map<String, Entry> read(List<String> mlsd, List<String> list) {
      return Listing.read(mlsd, list, true, Duration.ZERO);
   }
}
