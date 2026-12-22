package com.devlambda.mandorla.core.fs;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.FileStore;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/// Works on any NIO file system: the default one, a zip file system, or jimfs in tests.
public final class NioFileSource implements FileSource {

   private final FileSystem fileSystem;

   public NioFileSource() {
      this(FileSystems.getDefault());
   }

   public NioFileSource(FileSystem fileSystem) {
      this.fileSystem = fileSystem;
   }

   @Override
   public List<FileEntry> list(Path directory) throws IOException {
      List<FileEntry> entries = new ArrayList<>();
      try (DirectoryStream<Path> stream = Files.newDirectoryStream(directory)) {
         for (Path path : stream) {
            entries.add(read(path));
         }
      }
      return entries;
   }

   @Override
   public List<Path> roots() {
      List<Path> roots = new ArrayList<>();
      fileSystem.getRootDirectories().forEach(roots::add);
      return roots;
   }

   @Override
   public Optional<Space> space(Path path) {
      try {
         FileStore store = Files.getFileStore(path);
         return Optional.of(new Space(store.getTotalSpace(), store.getUsableSpace()));
      } catch (IOException | UnsupportedOperationException e) {
         return Optional.empty();
      }
   }

   private static FileEntry read(Path path) {
      String name = path.getFileName() == null ? path.toString() : path.getFileName().toString();
      try {
         BasicFileAttributes own = Files.readAttributes(path, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
         boolean link = own.isSymbolicLink();
         boolean directory = link ? Files.isDirectory(path) : own.isDirectory();
         return new FileEntry(path, name, directory, link, directory ? 0 : own.size(),
               own.lastModifiedTime().toInstant(), hidden(path, name), NioAttributeEditor.find(path),
               Optional.of(own.creationTime().toInstant()), Optional.of(own.lastAccessTime().toInstant()));
      } catch (IOException e) {
         // Unreadable entries (locked system files) still appear, so the listing matches what the OS shows.
         return new FileEntry(path, name, false, false, 0, Instant.EPOCH, hidden(path, name));
      }
   }

   private static boolean hidden(Path path, String name) {
      try {
         return Files.isHidden(path);
      } catch (IOException e) {
         return name.startsWith(".");
      }
   }
}
