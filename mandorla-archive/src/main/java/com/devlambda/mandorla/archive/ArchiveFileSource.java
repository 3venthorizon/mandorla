package com.devlambda.mandorla.archive;

import com.devlambda.mandorla.archive.ArchiveIndex.Node;
import com.devlambda.mandorla.core.fs.FileEntry;
import com.devlambda.mandorla.core.fs.FileSource;

import java.io.IOException;
import java.nio.file.NoSuchFileException;
import java.nio.file.NotDirectoryException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/// One archive. It has no roots of its own to show in the folder tree: it is reached through the folder holding it.
final class ArchiveFileSource implements FileSource {

   private final ArchiveFileSystem files;

   ArchiveFileSource(ArchiveFileSystem files) {
      this.files = files;
   }

   @Override
   public List<FileEntry> list(Path directory) throws IOException {
      Node listed = files.node((ArchivePath) directory, true);
      if (listed == null) throw new NoSuchFileException(directory.toString());
      if (!listed.directory) throw new NotDirectoryException(directory.toString());
      List<FileEntry> entries = new ArrayList<>();
      for (Node child : listed.children()) {
         Path path = directory.resolve(child.name);
         boolean link = child.target != null;
         Node target = link ? files.node((ArchivePath) path, true) : child;
         boolean folder = target != null && target.directory;
         entries.add(new FileEntry(path, child.name, folder, link, folder ? 0 : child.size, child.modified,
               child.name.startsWith(".")));
      }
      return entries;
   }

   @Override
   public List<Path> roots() {
      return List.of();
   }

   @Override
   public Optional<Space> space(Path path) {
      return Optional.empty();
   }

   @Override
   public String rootName(Path root) {
      return files.container().getFileName().toString();
   }

   @Override
   public Optional<Path> container(Path path) {
      return Optional.of(files.container());
   }

   @Override
   public boolean readOnly(Path path) {
      return true;
   }
}
