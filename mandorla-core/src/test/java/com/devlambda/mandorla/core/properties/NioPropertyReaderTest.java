package com.devlambda.mandorla.core.properties;

import com.devlambda.mandorla.core.fs.DosFlag;
import com.devlambda.mandorla.core.fs.FileEntry;
import com.devlambda.mandorla.core.fs.NioFileSource;
import com.devlambda.mandorla.core.properties.FileProperties.Detail;
import com.devlambda.mandorla.core.properties.Summary.Setting;
import com.google.common.jimfs.Configuration;
import com.google.common.jimfs.Jimfs;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.FileSystem;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.nio.file.attribute.UserDefinedFileAttributeView;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NioPropertyReaderTest {

   private final NioPropertyReader reader = new NioPropertyReader();

   @Test
   void windowsHasFlagsAnOwnerAndStreams() throws IOException {
      FileSystem fs = Jimfs.newFileSystem(Configuration.windows().toBuilder()
            .setAttributeViews("basic", "dos", "owner", "user").build());
      Path file = fs.getPath("C:\\a\\report.txt");
      Files.createDirectories(file.getParent());
      Files.writeString(file, "four");
      Files.setAttribute(file, "dos:readonly", true);
      Files.setAttribute(file, "dos:hidden", true);
      Files.getFileAttributeView(file, UserDefinedFileAttributeView.class)
            .write("Zone.Identifier", ByteBuffer.wrap(new byte[]{1}));

      FileProperties p = reader.read(entry(file));
      assertEquals(4, p.size());
      assertEquals(Optional.of(Set.of(DosFlag.READ_ONLY, DosFlag.HIDDEN)), p.flags());
      assertTrue(p.created().isPresent());
      assertTrue(p.owner().isPresent());
      assertTrue(p.unix().isEmpty());
      assertTrue(p.changed().isEmpty());
      assertEquals(List.of(new Detail("Streams", "Zone.Identifier")), p.details());
   }

   @Test
   void unixHasPermissionsAndLowLevelDetails() throws IOException {
      FileSystem fs = Jimfs.newFileSystem(Configuration.unix().toBuilder()
            .setAttributeViews("basic", "owner", "posix", "unix", "dos").build());
      Path file = Files.createDirectories(fs.getPath("/srv")).resolve("deploy.sh");
      Files.writeString(file, "#!/bin/sh");
      Files.setLastModifiedTime(file, FileTime.from(Instant.parse("2026-01-01T00:00:00Z")));
      Path link = Files.createSymbolicLink(fs.getPath("/srv/latest"), file);

      FileProperties p = reader.read(entry(file));
      // POSIX permissions win over the DOS attributes that Linux keeps in extended attributes.
      assertTrue(p.flags().isEmpty());
      assertTrue(p.unix().isPresent());
      assertEquals(p.unix().map(u -> u.owner()), p.owner());
      assertTrue(p.changed().isPresent());
      assertEquals(List.of("Inode", "Device", "Hard links"),
            p.details().stream()
                  .map(Detail::label)
                  .toList());
      assertEquals(Optional.of("/srv/deploy.sh"), reader.read(entry(link)).target());
   }

   @Test
   void aSummaryTellsWhereTheEntriesDiffer() throws IOException {
      FileSystem fs = Jimfs.newFileSystem(Configuration.windows().toBuilder()
            .setAttributeViews("basic", "dos").build());
      Path folder = Files.createDirectories(fs.getPath("C:\\a"));
      Path one = Files.writeString(folder.resolve("one.txt"), "1");
      Path two = Files.writeString(folder.resolve("two.txt"), "22");
      Files.createDirectory(folder.resolve("sub"));
      Files.setAttribute(one, "dos:readonly", true);
      Files.setAttribute(one, "dos:archive", true);
      Files.setAttribute(two, "dos:archive", true);
      Files.setLastModifiedTime(one, FileTime.from(Instant.parse("2026-01-01T00:00:00Z")));
      Files.setLastModifiedTime(two, FileTime.from(Instant.parse("2026-02-01T00:00:00Z")));

      Summary s = reader.summarize(List.of(entry(one), entry(two)));
      assertEquals(2, s.files());
      assertEquals(0, s.folders());
      assertEquals(3, s.size());
      assertEquals(Instant.parse("2026-01-01T00:00:00Z"), s.earliest());
      assertEquals(Instant.parse("2026-02-01T00:00:00Z"), s.latest());
      assertEquals(Optional.of(Setting.MIXED), s.flag(DosFlag.READ_ONLY));
      assertEquals(Optional.of(Setting.ON), s.flag(DosFlag.ARCHIVE));
      assertEquals(Optional.of(Setting.OFF), s.flag(DosFlag.SYSTEM));
      assertEquals(1, reader.summarize(new NioFileSource(fs).list(folder)).folders());
   }

   @Test
   void devicesAreShownAsLinuxDoes() {
      assertEquals("259,2", NioPropertyReader.device(259 << 8 | 2));
      assertEquals("8,1", NioPropertyReader.device(0x801));
   }

   private static FileEntry entry(Path path) throws IOException {
      return new NioFileSource(path.getFileSystem()).list(path.getParent()).stream()
            .filter(e -> e.path().equals(path))
            .findFirst()
            .orElseThrow();
   }
}
