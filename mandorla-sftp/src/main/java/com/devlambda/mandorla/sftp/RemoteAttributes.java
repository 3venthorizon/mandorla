package com.devlambda.mandorla.sftp;

import org.apache.sshd.sftp.client.SftpClient.Attributes;

import java.nio.file.attribute.FileTime;
import java.nio.file.attribute.GroupPrincipal;
import java.nio.file.attribute.PosixFileAttributes;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.UserPrincipal;
import java.util.EnumSet;
import java.util.Set;

/// What the server says about one file. The owner and group are only known as numbers here.
record RemoteAttributes(Attributes raw) implements PosixFileAttributes {

   private static final FileTime UNKNOWN = FileTime.fromMillis(0);
   private static final int HIGHEST = 0400;

   private static Set<PosixFilePermission> allowedBy(int mode) {
      Set<PosixFilePermission> permissions = EnumSet.noneOf(PosixFilePermission.class);
      // They are declared in the order of the bits, from the highest.
      for (PosixFilePermission permission : PosixFilePermission.values()) {
         if ((mode & HIGHEST >> permission.ordinal()) != 0) permissions.add(permission);
      }
      return permissions;
   }

   static int mode(Set<PosixFilePermission> permissions) {
      return permissions.stream()
            .mapToInt(p -> HIGHEST >> p.ordinal())
            .sum();
   }

   @Override
   public Set<PosixFilePermission> permissions() {
      return allowedBy(raw.getPermissions());
   }

   @Override
   public UserPrincipal owner() {
      return new Account(String.valueOf(raw.getUserId()));
   }

   @Override
   public GroupPrincipal group() {
      return new Account(String.valueOf(raw.getGroupId()));
   }

   @Override
   public FileTime lastModifiedTime() {
      return raw.getModifyTime() == null ? UNKNOWN : raw.getModifyTime();
   }

   @Override
   public FileTime lastAccessTime() {
      return raw.getAccessTime() == null ? lastModifiedTime() : raw.getAccessTime();
   }

   @Override
   public FileTime creationTime() {
      return lastModifiedTime();
   }

   @Override
   public boolean isRegularFile() {
      return raw.isRegularFile();
   }

   @Override
   public boolean isDirectory() {
      return raw.isDirectory();
   }

   @Override
   public boolean isSymbolicLink() {
      return raw.isSymbolicLink();
   }

   @Override
   public boolean isOther() {
      return !isRegularFile() && !isDirectory() && !isSymbolicLink();
   }

   @Override
   public long size() {
      return raw.getSize();
   }

   @Override
   public Object fileKey() {
      return null;
   }

   /// A user or a group, by name or number.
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
