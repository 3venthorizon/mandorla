package com.devlambda.mandorla.ftp;

import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.nio.file.attribute.GroupPrincipal;
import java.nio.file.attribute.PosixFileAttributeView;
import java.nio.file.attribute.PosixFileAttributes;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.UserPrincipal;
import java.util.Set;

record FtpAttributeView(Path path, boolean follow) implements PosixFileAttributeView {

   @Override
   public String name() {
      return "posix";
   }

   @Override
   public PosixFileAttributes readAttributes() throws IOException {
      return FtpProvider.read(path, follow);
   }

   @Override
   public void setTimes(FileTime modified, FileTime accessed, FileTime created) throws IOException {
      if (modified != null) FtpProvider.setModified(path, modified.toInstant());
   }

   @Override
   public void setPermissions(Set<PosixFilePermission> permissions) throws IOException {
      FtpProvider.setMode(path, FtpAttributes.mode(permissions));
   }

   @Override
   public UserPrincipal getOwner() throws IOException {
      return readAttributes().owner();
   }

   @Override
   public void setOwner(UserPrincipal owner) throws IOException {
      throw new IOException("FTP cannot change the owner");
   }

   @Override
   public void setGroup(GroupPrincipal group) throws IOException {
      throw new IOException("FTP cannot change the group");
   }
}
