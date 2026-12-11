package com.devlambda.mandorla.core.fs;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.FileSystem;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.NotDirectoryException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.google.common.jimfs.Configuration;
import com.google.common.jimfs.Jimfs;

class DirectoryServiceTest {

   private final DirectoryService service = new DirectoryService();

   private FileSystem fileSystem;
   private Path root;

   @BeforeEach
   void setUp() throws IOException {
      fileSystem = Jimfs.newFileSystem(Configuration.unix());
      root = fileSystem.getPath("/work");
      Files.createDirectories(root);
   }

   @AfterEach
   void tearDown() throws IOException {
      fileSystem.close();
   }

   @Test
   void listsEntriesWithKindSizeAndHiddenFlag() throws IOException {
      Files.createDirectory(root.resolve("folder"));
      Files.writeString(root.resolve("notes.txt"), "hello");
      Files.writeString(root.resolve(".secret"), "x");

      List<FsEntry> entries = listAll(root);

      assertEquals(3, entries.size());
      FsEntry folder = find(entries, "folder");
      FsEntry notes = find(entries, "notes.txt");
      FsEntry secret = find(entries, ".secret");
      assertTrue(folder.isDirectory());
      assertEquals(FsEntry.Kind.FILE, notes.kind());
      assertEquals(5, notes.size());
      assertEquals("txt", notes.extension());
      assertTrue(secret.hidden());
      assertFalse(notes.hidden());
      assertEquals("", secret.extension());
   }

   @Test
   void splitsLargeDirectoriesIntoBatches() throws IOException {
      for (int i = 0; i < 10; i++) {
         Files.createFile(root.resolve("f" + i));
      }

      List<Integer> batchSizes = new ArrayList<>();
      service.list(root, 4, batch -> batchSizes.add(batch.size()), () -> false);

      assertEquals(List.of(4, 4, 2), batchSizes);
   }

   @Test
   void emptyDirectoryProducesNoBatches() throws IOException {
      List<Integer> batchSizes = new ArrayList<>();

      service.list(root, 4, batch -> batchSizes.add(batch.size()), () -> false);

      assertTrue(batchSizes.isEmpty());
   }

   @Test
   void stopsWhenCancelled() throws IOException {
      for (int i = 0; i < 10; i++) {
         Files.createFile(root.resolve("f" + i));
      }

      List<Integer> batchSizes = new ArrayList<>();
      service.list(root, 4, batch -> batchSizes.add(batch.size()), () -> !batchSizes.isEmpty());

      assertEquals(List.of(4), batchSizes);
   }

   @Test
   void missingDirectoryFails() {
      Path missing = root.resolve("missing");

      assertThrows(NoSuchFileException.class, () -> listAll(missing));
   }

   @Test
   void fileInsteadOfDirectoryFails() throws IOException {
      Path file = Files.createFile(root.resolve("plain"));

      assertThrows(NotDirectoryException.class, () -> listAll(file));
   }

   private List<FsEntry> listAll(Path directory) throws IOException {
      List<FsEntry> entries = new ArrayList<>();
      service.list(directory, DirectoryService.DEFAULT_BATCH_SIZE, entries::addAll, () -> false);

      return entries;
   }

   private FsEntry find(List<FsEntry> entries, String name) {
      return entries.stream().filter(entry -> entry.name().equals(name)).findFirst().orElseThrow();
   }
}
