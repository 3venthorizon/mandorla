package com.devlambda.mandorla.ftp;

import com.devlambda.mandorla.core.fs.UnixAttributes;
import com.devlambda.mandorla.ftp.Entry.Kind;

import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.nio.file.attribute.GroupPrincipal;
import java.nio.file.attribute.PosixFileAttributes;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.UserPrincipal;
import java.util.EnumSet;
import java.util.Set;

/// What the server says about one file.
final class FtpAttributes implements PosixFileAttributes {

   private static final int HIGHEST = 0400;

   private final Path path;
   private final Entry entry;
   private FileTime modified;

   FtpAttributes(Path path, Entry entry) {
      this.path = path;
      this.entry = entry;
   }

   static int mode(Set<PosixFilePermission> permissions) {
      return permissions.stream()
            .mapToInt(p -> HIGHEST >> p.ordinal())
            .sum();
   }

   @Override
   public Set<PosixFilePermission> permissions() {
      int mode = entry.unix().map(UnixAttributes::mode).orElseThrow(UnsupportedOperationException::new);
      Set<PosixFilePermission> permissions = EnumSet.noneOf(PosixFilePermission.class);
      // They are declared in the order of the bits, from the highest.
      for (PosixFilePermission permission : PosixFilePermission.values()) {
         if ((mode & HIGHEST >> permission.ordinal()) != 0) permissions.add(permission);
      }
      return permissions;
   }

   @Override
   public UserPrincipal owner() {
      return new Account(entry.unix().map(UnixAttributes::owner).orElse(""));
   }

   @Override
   public GroupPrincipal group() {
      return new Account(entry.unix().map(UnixAttributes::group).orElse(""));
   }

   /// May take a request, so walking through folders without asking for it is much faster.
   @Override
   public synchronized FileTime lastModifiedTime() {
      if (modified == null) {
         modified = FileTime.from(((FtpPath) path).getFileSystem().modified(path, entry));
      }
      return modified;
   }

   /// FTP does not tell it.
   @Override
   public FileTime lastAccessTime() {
      return FileTime.fromMillis(0);
   }

   @Override
   public FileTime creationTime() {
      return lastModifiedTime();
   }

   @Override
   public boolean isRegularFile() {
      return entry.kind() == Kind.FILE;
   }

   @Override
   public boolean isDirectory() {
      return entry.kind() == Kind.FOLDER || entry.kind() == Kind.FOLDER_OR_LINK;
   }

   @Override
   public boolean isSymbolicLink() {
      return entry.kind() == Kind.LINK;
   }

   /// A folder that may be a link is both, as NIO has it for the junctions of Windows. Those are not gone into.
   @Override
   public boolean isOther() {
      return entry.kind() == Kind.OTHER || entry.kind() == Kind.FOLDER_OR_LINK;
   }

   @Override
   public long size() {
      return entry.size();
   }

   @Override
   public Object fileKey() {
      return null;
   }

   /// A user or a group.
   record Account(String name) implements GroupPrincipal {

      @Override
      public String getName() {
         return name;
      }

      @Override
      public String toString() {
         return name;
      }
   }
}
