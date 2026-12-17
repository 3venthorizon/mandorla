package com.devlambda.mandorla.core.fs;

import java.io.IOException;
import java.nio.file.FileSystemException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFileAttributeView;
import java.nio.file.attribute.UserPrincipalLookupService;
import java.nio.file.attribute.UserPrincipalNotFoundException;
import java.security.Principal;
import java.util.Map;
import java.util.Optional;

/// For file systems with the `unix` view of the JDK: those of Linux and macOS.
public final class NioAttributeEditor implements AttributeEditor {

   private static final String VIEW = "unix";

   /// Empty where the file system has no such attributes, as on Windows. Of a link, these are its own.
   static Optional<UnixAttributes> find(Path path) throws IOException {
      if (!path.getFileSystem().supportedFileAttributeViews().contains(VIEW)) {
         return Optional.empty();
      }
      Map<String, Object> values = Files.readAttributes(path, VIEW + ":mode,owner,group", LinkOption.NOFOLLOW_LINKS);
      return Optional.of(new UnixAttributes((int) values.get("mode"), ((Principal) values.get("owner")).getName(),
            ((Principal) values.get("group")).getName()));
   }

   @Override
   public UnixAttributes read(Path path) throws IOException {
      return find(path).orElseThrow(() -> new IOException("There are no Unix permissions on this drive"));
   }

   @Override
   public void setMode(Path path, int mode) throws IOException {
      attempt("Only its owner can change the permissions", () -> Files.setAttribute(path, VIEW + ":mode", mode));
   }

   @Override
   public void setOwner(Path path, String owner) throws IOException {
      try {
         attempt("Only an administrator can change the owner",
               () -> view(path).setOwner(lookup(path).lookupPrincipalByName(owner)));
      } catch (UserPrincipalNotFoundException e) {
         throw new IOException("There is no user " + owner, e);
      }
   }

   @Override
   public void setGroup(Path path, String group) throws IOException {
      try {
         attempt("Only its owner can change the group, and only to one they belong to",
               () -> view(path).setGroup(lookup(path).lookupPrincipalByGroupName(group)));
      } catch (UserPrincipalNotFoundException e) {
         throw new IOException("There is no group " + group, e);
      }
   }

   private static PosixFileAttributeView view(Path path) {
      return Files.getFileAttributeView(path, PosixFileAttributeView.class, LinkOption.NOFOLLOW_LINKS);
   }

   private static UserPrincipalLookupService lookup(Path path) {
      return path.getFileSystem().getUserPrincipalLookupService();
   }

   /// The system only says that the operation is not permitted.
   private static void attempt(String refusal, Change change) throws IOException {
      try {
         change.run();
      } catch (FileSystemException e) {
         throw "Operation not permitted".equals(e.getReason()) ? new IOException(refusal, e) : e;
      }
   }

   @FunctionalInterface
   private interface Change {

      void run() throws IOException;
   }
}
