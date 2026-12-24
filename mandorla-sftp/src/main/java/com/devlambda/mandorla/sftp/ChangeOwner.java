package com.devlambda.mandorla.sftp;

import com.devlambda.mandorla.sftp.SshConnection.Result;

import java.io.IOException;
import java.nio.file.FileSystemException;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFileAttributes;
import java.nio.file.attribute.UserPrincipalNotFoundException;
import java.util.regex.Pattern;

/// Runs `chown` or `chgrp` on the server, as SFTP only takes numbers and does not tell which belongs to a name.
record ChangeOwner(Path path, String command, String account) {

   static final String NOT_PERMITTED = "Operation not permitted";

   private static final String UNCHANGED = "The server did not change it. It may allow SFTP only";

   private static final Pattern UNKNOWN = Pattern.compile("invalid (user|group|spec)|illegal (user|group) name|unknown"
         + " (user|group)", Pattern.CASE_INSENSITIVE);

   void run() throws IOException {
      // After a colon, `chown` expects a group.
      if (account.contains(":")) throw new UserPrincipalNotFoundException(account);
      String before = number();
      Result result = RemoteProvider.of(path).connection().execute("env LC_ALL=C " + command + " -h -- "
            + quote(account) + " " + quote(path.toAbsolutePath().toString()));
      if (result.exit() != 0) throw failure(result.errors());
      // A server that only offers SFTP ignores the command and does not say so.
      if (number().equals(before) && !account.equals(before)) throw new IOException(UNCHANGED);
   }

   /// In single quotes, everything but a quote is literal. Some shells also give the backslash a meaning there, so
   /// both are put outside, with a backslash before them.
   static String quote(String text) {
      return "'" + text.replaceAll("['\\\\]", "'\\\\$0'") + "'";
   }

   private String number() throws IOException {
      PosixFileAttributes attributes = RemoteProvider.read(path, false);
      return ("chown".equals(command) ? attributes.owner() : attributes.group()).getName();
   }

   private IOException failure(String errors) {
      if (errors.contains(NOT_PERMITTED)) return new FileSystemException(path.toString(), null, NOT_PERMITTED);
      if (UNKNOWN.matcher(errors).find()) return new UserPrincipalNotFoundException(account);
      return new IOException(
            errors.lines()
                  .findFirst()
                  .orElse(UNCHANGED));
   }
}
