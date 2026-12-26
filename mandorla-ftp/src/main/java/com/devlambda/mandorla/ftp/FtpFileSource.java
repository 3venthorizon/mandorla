package com.devlambda.mandorla.ftp;

import com.devlambda.mandorla.core.fs.FileEntry;
import com.devlambda.mandorla.core.fs.FileSource;
import com.devlambda.mandorla.ftp.Entry.Kind;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

/// One server. Everything about the files comes with the listing itself; only links need a further request each.
final class FtpFileSource implements FileSource {

   private final FtpFileSystem files;
   private final Supplier<String> name;

   FtpFileSource(FtpFileSystem files, Supplier<String> name) {
      this.files = files;
      this.name = name;
   }

   @Override
   public List<FileEntry> list(Path directory) throws IOException {
      List<FileEntry> entries = new ArrayList<>();
      for (Entry entry : files.entries(directory)) {
         entries.add(read(directory.resolve(entry.name()), entry));
      }
      return entries;
   }

   @Override
   public List<Path> roots() {
      return List.of(files.getPath("/"));
   }

   /// FTP does not tell it.
   @Override
   public Optional<Space> space(Path path) {
      return Optional.empty();
   }

   @Override
   public String rootName(Path root) {
      return name.get();
   }

   @Override
   public boolean remote(Path path) {
      return true;
   }

   private FileEntry read(Path path, Entry entry) throws IOException {
      boolean link = entry.kind() == Kind.LINK;
      boolean folder = entry.kind() == Kind.FOLDER || entry.kind() == Kind.FOLDER_OR_LINK;
      boolean directory = link ? files.isFolder(path) : folder;
      return new FileEntry(path, entry.name(), directory, link, directory ? 0 : entry.size(), entry.modified(),
            entry.name().startsWith("."), entry.unix(), Optional.empty(), Optional.empty());
   }
}
