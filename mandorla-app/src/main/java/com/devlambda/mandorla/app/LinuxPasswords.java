package com.devlambda.mandorla.app;

import com.devlambda.mandorla.core.server.Passwords;
import com.devlambda.mandorla.core.server.Server;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/// The keyring of Linux desktops, through the `secret-tool` command of libsecret. The desktop may ask the user to
/// unlock it.
final class LinuxPasswords implements Passwords {

   private static final List<String> OURS = List.of("application", "mandorla-commander", "server");

   /// Without a desktop there is no keyring, and the command says so. If only the password is missing, it says nothing.
   @Override
   public boolean available() {
      try {
         return run("", List.of("secret-tool", "lookup"), "none").errors().isEmpty();
      } catch (IOException e) {
         return false;
      }
   }

   @Override
   public Optional<String> find(Server server) {
      try {
         Result result = run("", List.of("secret-tool", "lookup"), server.toString());
         return result.exit() == 0 ? Optional.of(result.output()) : Optional.empty();
      } catch (IOException e) {
         return Optional.empty();
      }
   }

   /// The password is not an argument, as every user can see those.
   @Override
   public void save(Server server, String password) throws IOException {
      check(run(password, List.of("secret-tool", "store", "--label=Mandorla Commander: " + server),
            server.toString()));
   }

   @Override
   public void forget(Server server) throws IOException {
      if (find(server).isPresent()) check(run("", List.of("secret-tool", "clear"), server.toString()));
   }

   private static void check(Result result) throws IOException {
      if (result.exit() == 0) return;
      throw new IOException(result.errors().isEmpty() ? "The keyring refused" : result.errors());
   }

   private static Result run(String input, List<String> command, String server) throws IOException {
      List<String> whole = new ArrayList<>(command);
      whole.addAll(OURS);
      whole.add(server);
      Process process = new ProcessBuilder(whole).start();
      try {
         try (OutputStream in = process.getOutputStream()) {
            in.write(input.getBytes(StandardCharsets.UTF_8));
         }
         // Short enough for the pipes, so one after the other will do.
         String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
         String errors = new String(process.getErrorStream().readAllBytes(), StandardCharsets.UTF_8).strip();
         return new Result(process.waitFor(), output, errors);
      } catch (InterruptedException e) {
         Thread.currentThread().interrupt();
         throw new IOException("Interrupted", e);
      }
   }

   private record Result(int exit, String output, String errors) {
   }
}
