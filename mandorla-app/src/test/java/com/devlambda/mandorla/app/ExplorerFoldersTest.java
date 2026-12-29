package com.devlambda.mandorla.app;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/// In a key of its own, so that the folders of whoever runs the tests keep opening as they do.
@EnabledOnOs(OS.WINDOWS)
class ExplorerFoldersTest {

   private static final String CLASSES = "Software\\MandorlaTest" + ProcessHandle.current().pid();
   private static final String FOLDERS = CLASSES + "\\Directory";
   private static final String DRIVES = CLASSES + "\\Drive";
   private static final Path LAUNCHER = Path.of("C:\\Some Folder\\Mandorla Commander.exe");

   private final ExplorerFolders choice = new ExplorerFolders(LAUNCHER, CLASSES);

   @AfterEach
   void clean() throws IOException {
      WindowsRegistry.removeTree(CLASSES);
   }

   @Test
   void takesFoldersAndDrivesAndGivesThemBack() throws IOException {
      assertFalse(choice.isOn());
      choice.set(true);
      assertTrue(choice.isOn());
      assertEquals(Optional.of("open"), WindowsRegistry.read(FOLDERS + "\\shell", null));
      assertEquals(Optional.of("\"" + LAUNCHER + "\" \"%1\""), command(FOLDERS));
      assertEquals(Optional.of("\"" + LAUNCHER + "\" %1"), command(DRIVES));

      choice.set(false);
      assertFalse(choice.isOn());
      assertEquals(Optional.empty(), WindowsRegistry.read(FOLDERS + "\\shell", null));
      assertEquals(Optional.empty(), command(FOLDERS));
      assertEquals(Optional.empty(), command(DRIVES));
   }

   @Test
   void keepsWhatOthersHaveThere() throws IOException {
      WindowsRegistry.write(FOLDERS, "Kept", "yes");
      WindowsRegistry.write(FOLDERS + "\\shell\\other\\command", null, "other.exe");
      choice.set(true);
      choice.set(false);
      assertEquals(Optional.of("yes"), WindowsRegistry.read(FOLDERS, "Kept"));
      assertEquals(Optional.of("other.exe"), WindowsRegistry.read(FOLDERS + "\\shell\\other\\command", null));
   }

   @Test
   void leavesAnotherFileManagerAlone() throws IOException {
      choice.set(true);
      WindowsRegistry.write(FOLDERS + "\\shell\\open\\command", null, "\"C:\\Tools\\other.exe\" \"%1\"");
      assertFalse(choice.isOn());
      choice.set(false);
      assertEquals(Optional.of("\"C:\\Tools\\other.exe\" \"%1\""), command(FOLDERS));
      assertEquals(Optional.of("open"), WindowsRegistry.read(FOLDERS + "\\shell", null));
      assertEquals(Optional.empty(), command(DRIVES));
   }

   private static Optional<String> command(String kind) throws IOException {
      return WindowsRegistry.read(kind + "\\shell\\open\\command", null);
   }
}
