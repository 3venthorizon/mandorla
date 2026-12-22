package com.devlambda.mandorla.sftp;

import com.devlambda.mandorla.core.fs.FileEntry;
import com.devlambda.mandorla.core.fs.FileSource;
import org.apache.sshd.sftp.client.SftpClient.Attributes;
import org.apache.sshd.sftp.client.SftpClient.DirEntry;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

/// One server. Everything about the files comes with the listing itself; only links need a further request each.
final class RemoteFileSource implements FileSource {

   private final RemoteFileSystem files;
   private final Supplier<String> name;

   RemoteFileSource(RemoteFileSystem files, Supplier<String> name) {
      this.files = files;
      this.name = name;
   }

   @Override
   public List<FileEntry> list(Path directory) throws IOException {
      List<FileEntry> entries = new ArrayList<>();
      for (DirEntry entry : files.entries(directory)) {
         entries.add(read(directory.resolve(entry.getFilename()), entry.getFilename(), entry.getAttributes()));
      }
      return entries;
   }

   @Override
   public List<Path> roots() {
      return List.of(files.getPath("/"));
   }

   @Override
   public Optional<Space> space(Path path) {
      return files.space(path);
   }

   @Override
   public String rootName(Path root) {
      return name.get();
   }

   @Override
   public boolean remote(Path path) {
      return true;
   }

   private FileEntry read(Path path, String entryName, Attributes raw) {
      RemoteAttributes attributes = new RemoteAttributes(raw);
      boolean link = attributes.isSymbolicLink();
      boolean directory = link ? Files.isDirectory(path) : attributes.isDirectory();
      // SFTP tells no time of creation.
      return new FileEntry(path, entryName, directory, link, directory ? 0 : attributes.size(),
            attributes.lastModifiedTime().toInstant(), entryName.startsWith("."), Optional.of(files.unix(raw)),
            Optional.empty(), Optional.ofNullable(raw.getAccessTime()).map(FileTime::toInstant));
   }
}
