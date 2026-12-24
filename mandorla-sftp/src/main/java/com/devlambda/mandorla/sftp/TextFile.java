package com.devlambda.mandorla.sftp;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.PosixFileAttributeView;
import java.nio.file.attribute.PosixFilePermission;
import java.util.List;
import java.util.Set;

import static java.nio.file.attribute.PosixFilePermission.OWNER_EXECUTE;
import static java.nio.file.attribute.PosixFilePermission.OWNER_READ;
import static java.nio.file.attribute.PosixFilePermission.OWNER_WRITE;

/// The files in an `.ssh` folder, here or on a server. SSH ignores them if others may write there.
final class TextFile {

   private TextFile() {
   }

   static List<String> lines(Path file) throws IOException {
      if (!Files.exists(file)) return List.of();
      return text(file).lines()
            .toList();
   }

   /// Adds a line and leaves the others as they are.
   static void append(Path file, String line) throws IOException {
      createFolder(file.getParent());
      boolean made = !Files.exists(file);
      String before = made ? "" : text(file);
      String separator = before.isEmpty() || before.endsWith("\n") ? "" : "\n";
      try (OutputStream out = Files.newOutputStream(file, StandardOpenOption.CREATE, StandardOpenOption.APPEND)) {
         out.write((separator + line + "\n").getBytes(StandardCharsets.UTF_8));
      }
      if (made) restrict(file, Set.of(OWNER_READ, OWNER_WRITE));
   }

   /// For what nobody else may read, not even for a moment. Fails if the file exists.
   static void createSecret(Path file, byte[] content) throws IOException {
      createFolder(file.getParent());
      try (OutputStream out = Files.newOutputStream(file, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)) {
         restrict(file, Set.of(OWNER_READ, OWNER_WRITE));
         out.write(content);
      }
   }

   private static String text(Path file) throws IOException {
      try (InputStream in = Files.newInputStream(file)) {
         return new String(in.readAllBytes(), StandardCharsets.UTF_8);
      }
   }

   private static void createFolder(Path folder) throws IOException {
      if (!Files.isDirectory(folder)) {
         Files.createDirectory(folder);
         restrict(folder, Set.of(OWNER_READ, OWNER_WRITE, OWNER_EXECUTE));
      }
   }

   /// On Windows, the user's folder is closed to others already.
   private static void restrict(Path path, Set<PosixFilePermission> permissions) throws IOException {
      PosixFileAttributeView view = Files.getFileAttributeView(path, PosixFileAttributeView.class,
            LinkOption.NOFOLLOW_LINKS);
      if (view != null) view.setPermissions(permissions);
   }
}
