package com.devlambda.mandorla.app;

import com.devlambda.mandorla.core.operation.Trash;

import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

/// The trash of Linux desktops, through the `gio` command of GLib. AWT supports it on hardly any of them.
final class GioTrash implements Trash {

   private static final String CAN_TRASH = "access::can-trash";

   /// Some places have no trash, such as a file system that belongs to the system or to another user.
   @Override
   public Optional<String> objection(Path path) {
      try {
         Result result = gio("info", "--nofollow-symlinks", "--attributes=" + CAN_TRASH, path.toString());
         // Any other problem is no reason to offer permanent deletion; moveToTrash will meet and report it.
         boolean refused = result.output().lines()
               .map(String::strip)
               .anyMatch((CAN_TRASH + ": FALSE")::equals);
         return refused ? Optional.of("There is no trash for this folder") : Optional.empty();
      } catch (IOException e) {
         return Optional.of("No trash available on this system");
      }
   }

   @Override
   public void moveToTrash(Path path) throws IOException {
      Result result = gio("trash", path.toString());
      if (result.exit() != 0) {
         // After "gio: file:///the/file: ".
         String reason = result.output().substring(result.output().lastIndexOf(": ") + 1).strip();
         throw new IOException(reason.isEmpty() ? "Could not be moved to the trash" : reason);
      }
   }

   @Override
   public String name() {
      return "trash";
   }

   private static Result gio(String... arguments) throws IOException {
      ProcessBuilder builder = new ProcessBuilder("gio").redirectErrorStream(true);
      builder.command().addAll(List.of(arguments));
      Process process = builder.start();
      try {
         process.getOutputStream().close();
         String output = new String(process.getInputStream().readAllBytes(), Charset.defaultCharset()).strip();
         return new Result(process.waitFor(), output);
      } catch (InterruptedException e) {
         Thread.currentThread().interrupt();
         throw new IOException("Interrupted", e);
      }
   }

   private record Result(int exit, String output) {
   }
}
