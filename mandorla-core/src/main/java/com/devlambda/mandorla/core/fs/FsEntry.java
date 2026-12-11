package com.devlambda.mandorla.core.fs;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.Instant;

/**
 * Immutable snapshot of one directory entry, read once per listing so that sorting and rendering never touch the disk
 * again. A symbolic link reports the kind of its target; a broken link is {@link Kind#OTHER}.
 */
public record FsEntry(Path path, String name, Kind kind, long size, Instant modified, boolean hidden, boolean symlink) {

   public enum Kind {
      FILE, DIRECTORY, OTHER
   }

   public static FsEntry read(Path path) throws IOException {
      boolean symlink = Files.isSymbolicLink(path);
      BasicFileAttributes attributes = readAttributes(path, symlink);
      Path fileName = path.getFileName();
      String name = fileName == null ? path.toString() : fileName.toString();
      Kind kind = kindOf(attributes);
      long size = kind == Kind.FILE ? attributes.size() : 0;
      Instant modified = attributes.lastModifiedTime().toInstant();

      return new FsEntry(path, name, kind, size, modified, isHidden(path), symlink);
   }

   public boolean isDirectory() {
      return kind == Kind.DIRECTORY;
   }

   /**
    * Text after the last dot of a file name; empty for directories, other entries and names without an extension
    * (a leading dot does not start an extension).
    */
   public String extension() {
      int dot = name.lastIndexOf('.');

      return kind != Kind.FILE || dot <= 0 ? "" : name.substring(dot + 1);
   }

   private static BasicFileAttributes readAttributes(Path path, boolean symlink) throws IOException {
      try {
         return Files.readAttributes(path, BasicFileAttributes.class);
      } catch (IOException e) {
         if (!symlink) {
            throw e;
         }

         return Files.readAttributes(path, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
      }
   }

   private static Kind kindOf(BasicFileAttributes attributes) {
      if (attributes.isDirectory()) {
         return Kind.DIRECTORY;
      }

      return attributes.isRegularFile() ? Kind.FILE : Kind.OTHER;
   }

   private static boolean isHidden(Path path) {
      try {
         return Files.isHidden(path);
      } catch (IOException e) {
         return false;
      }
   }
}
