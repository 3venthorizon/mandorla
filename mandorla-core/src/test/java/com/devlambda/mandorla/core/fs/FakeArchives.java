package com.devlambda.mandorla.core.fs;

import com.google.common.jimfs.Configuration;
import com.google.common.jimfs.Jimfs;

import java.io.IOException;
import java.nio.file.FileSystem;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

/// One archive, `file`, whose contents are those of the file system `inside`; files named `.zip` are archives.
public final class FakeArchives implements Archives {

   public final FileSystem inside = Jimfs.newFileSystem(Configuration.unix());
   private final Path file;

   public FakeArchives(FileSources sources, Path file) {
      this.file = file;
      sources.add(inside, new Source());
   }

   public Path root() {
      return inside.getPath("/");
   }

   @Override
   public boolean opens(Path path) {
      return path.getFileName().toString().endsWith(".zip");
   }

   @Override
   public Path open(Path path) throws IOException {
      if (!path.equals(file)) throw new IOException("Not an archive");
      return root();
   }

   @Override
   public Path extract(Path path) throws IOException {
      return Files.copy(path, file.resolveSibling("extracted-" + path.getFileName()));
   }

   private final class Source implements FileSource {

      private final NioFileSource files = new NioFileSource(inside);

      @Override
      public List<FileEntry> list(Path directory) throws IOException {
         return files.list(directory);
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
         return file.getFileName().toString();
      }

      @Override
      public Optional<Path> container(Path path) {
         return Optional.of(file);
      }

      @Override
      public boolean readOnly(Path path) {
         return true;
      }
   }
}
