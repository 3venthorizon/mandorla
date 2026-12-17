package com.devlambda.mandorla.sftp;

import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.nio.file.attribute.GroupPrincipal;
import java.nio.file.attribute.PosixFileAttributeView;
import java.nio.file.attribute.PosixFileAttributes;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.UserPrincipal;
import java.util.Set;

record RemoteAttributeView(Path path, boolean follow) implements PosixFileAttributeView {

   @Override
   public String name() {
      return "posix";
   }

   @Override
   public PosixFileAttributes readAttributes() throws IOException {
      return RemoteProvider.read(path, follow);
   }

   @Override
   public void setTimes(FileTime modified, FileTime accessed, FileTime created) throws IOException {
      if (modified != null) RemoteProvider.setModified(path, modified);
   }

   @Override
   public void setPermissions(Set<PosixFilePermission> permissions) throws IOException {
      RemoteProvider.setMode(path, RemoteAttributes.mode(permissions));
   }

   @Override
   public UserPrincipal getOwner() throws IOException {
      return readAttributes().owner();
   }

   @Override
   public void setOwner(UserPrincipal owner) throws IOException {
      new ChangeOwner(path, "chown", owner.getName()).run();
   }

   @Override
   public void setGroup(GroupPrincipal group) throws IOException {
      new ChangeOwner(path, "chgrp", group.getName()).run();
   }
}
