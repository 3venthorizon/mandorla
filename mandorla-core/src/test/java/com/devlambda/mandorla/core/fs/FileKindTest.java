package com.devlambda.mandorla.core.fs;

import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

class FileKindTest {

   @Test
   void extensionsAreLowerCaseAndNeverTheWholeName() {
      assertEquals("jpg", FileKind.extension("Photo.JPG"));
      assertEquals("gz", FileKind.extension("a.tar.gz"));
      assertEquals("", FileKind.extension(".bashrc"));
      assertEquals("", FileKind.extension("trailing."));
      assertEquals("", FileKind.extension("Makefile"));
   }

   @Test
   void kindsComeFromTheExtension() {
      assertEquals(FileKind.PICTURE, FileKind.ofName("Kyoto.JPG"));
      assertEquals(FileKind.SPREADSHEET, FileKind.ofName("budget.xlsx"));
      assertEquals(FileKind.CODE, FileKind.ofName("Main.java"));
      assertEquals(FileKind.TEXT, FileKind.ofName("README.md"));
      assertEquals(FileKind.PROGRAM, FileKind.ofName("setup.exe"));
      assertEquals(FileKind.FILE, FileKind.ofName("Makefile"));
      assertEquals(FileKind.FILE, FileKind.ofName("data.xyz"));
   }

   @Test
   void archivesAreThoseThatOpenLikeFolders() {
      assertEquals(FileKind.ARCHIVE, FileKind.ofName("backup.tar.gz"));
      assertEquals(FileKind.ARCHIVE, FileKind.ofName("tool.jar"));
      assertEquals(Optional.of(ArchiveFormat.TAR_GZ), ArchiveFormat.of("Backup.TGZ"));
      assertEquals(Optional.of(ArchiveFormat.TAR), ArchiveFormat.of("a.tar"));
      assertEquals(Optional.empty(), ArchiveFormat.of(".zip"));
      assertEquals(Optional.empty(), ArchiveFormat.of("notes.gz"));
   }

   @Test
   void foldersAreFoldersWhateverTheirName() {
      FileEntry folder = new FileEntry(Path.of("photos.zip"), "photos.zip", true, false, 0, Instant.EPOCH, false);
      assertEquals(FileKind.FOLDER, FileKind.of(folder));
   }
}
