package com.devlambda.mandorla.core.fs;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/// On real files, as jimfs cannot change a mode. Runs when the Linux packages are built.
class NioAttributeEditorTest {

   private final NioAttributeEditor editor = new NioAttributeEditor();

   @TempDir
   private Path folder;

   @Test
   @EnabledOnOs({OS.LINUX, OS.MAC})
   void everyBitCanBeChangedAndIsListed() throws IOException {
      Path shared = Files.createDirectory(folder.resolve("shared"));
      editor.setMode(shared, 02775);
      assertEquals(02775, editor.read(shared).mode());
      FileEntry listed = new NioFileSource().list(folder).getFirst();
      assertEquals(editor.read(shared), listed.unix().orElseThrow());
   }

   @Test
   @EnabledOnOs({OS.LINUX, OS.MAC})
   void aNameThatDoesNotExistIsReported() throws IOException {
      Path file = Files.createFile(folder.resolve("file"));
      assertEquals("There is no user nobody-at-all",
            assertThrows(IOException.class, () -> editor.setOwner(file, "nobody-at-all")).getMessage());
      assertEquals("There is no group nobody-at-all",
            assertThrows(IOException.class, () -> editor.setGroup(file, "nobody-at-all")).getMessage());
   }

   @Test
   @EnabledOnOs(OS.WINDOWS)
   void windowsHasNone() throws IOException {
      Files.createFile(folder.resolve("file"));
      assertTrue(new NioFileSource().list(folder).getFirst().unix().isEmpty());
   }
}
