package com.devlambda.mandorla.core.server;

import com.devlambda.mandorla.core.command.CommandRegistry;
import com.devlambda.mandorla.core.command.DefaultCommands;
import com.devlambda.mandorla.core.fs.FileSources;
import com.devlambda.mandorla.core.operation.Prompts;
import com.devlambda.mandorla.core.panel.Side;
import com.devlambda.mandorla.core.panel.Workspace;
import com.devlambda.mandorla.core.server.ServerPrompts.Question;
import com.devlambda.mandorla.core.server.Servers.Connected;

import java.io.IOException;
import java.nio.file.FileSystem;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/// Connecting and disconnecting, with all that has to be asked on the way. Used on the UI thread; whatever needs the
/// server runs on `io`.
public final class ServerCommands {

   private static final int MOST_KNOWN = 8;
   private static final String REFUSED = "That was not accepted. Try again.";

   private final Map<Protocol, Servers> servers;
   private final KeySetup keys;
   private final Passwords passwords;
   private final FileSources sources;
   private final Workspace workspace;
   private final ServerPrompts questions;
   private final Prompts prompts;
   private final Path localHome;
   private final Executor io;
   private final Executor ui;
   private final Map<FileSystem, Server> connected = new HashMap<>();
   private final Map<Server, Path> keyFiles = new HashMap<>();
   private List<Server> known = List.of();

   /// `localHome` is shown in place of a server that was disconnected.
   public ServerCommands(Map<Protocol, Servers> servers, KeySetup keys, Passwords passwords, FileSources sources,
         Workspace workspace, ServerPrompts questions, Prompts prompts, Path localHome, Executor io, Executor ui) {
      this.servers = Map.copyOf(servers);
      this.keys = keys;
      this.passwords = passwords;
      this.sources = sources;
      this.workspace = workspace;
      this.questions = questions;
      this.prompts = prompts;
      this.localHome = localHome;
      this.io = io;
      this.ui = ui;
   }

   /// `idle`: no files are being copied, which disconnecting would interrupt.
   public void install(CommandRegistry registry, BooleanSupplier idle) {
      registry.register(registry.find(DefaultCommands.CONNECT).orElseThrow().implemented(w -> true, w -> choose()));
      registry.register(registry.find(DefaultCommands.DISCONNECT).orElseThrow()
            .implemented(w -> w.active().remote() && idle.getAsBoolean(), w -> disconnect()));
   }

   /// The servers used before, the latest first.
   public List<Server> known() {
      return known;
   }

   public void setKnown(List<Server> used) {
      known = used.stream()
            .distinct()
            .limit(MOST_KNOWN)
            .toList();
      keyFiles.keySet().retainAll(known);
   }

   /// Those that the user chose, for servers among the known ones.
   public Map<Server, Path> keyFiles() {
      return Map.copyOf(keyFiles);
   }

   /// To be called after `setKnown`.
   public void setKeyFiles(Map<Server, Path> chosen) {
      keyFiles.clear();
      keyFiles.putAll(chosen);
      keyFiles.keySet().retainAll(known);
   }

   /// Opens the server in the active panel.
   public void connect(Server server) {
      connect(server, Optional.empty());
   }

   /// Without a key file, the one chosen earlier is used.
   private void connect(Server server, Optional<Path> keyFile) {
      Optional<Path> key = keyFile.or(() -> Optional.ofNullable(keyFiles.get(server)));
      Attempt attempt = new Attempt(workspace.activeSide(), server, key);
      attempt.showBusy();
      io.execute(() -> connect(attempt));
   }

   private void connect(Attempt attempt) {
      try {
         Connected result = of(attempt.server).connect(attempt.server, attempt);
         ui.execute(() -> connected(attempt, result));
      } catch (CancellationException e) {
         ui.execute(attempt::hideBusy);
      } catch (IOException | RuntimeException e) {
         ui.execute(() -> failed(attempt, e));
      }
   }

   private Servers of(Server server) {
      return servers.get(server.protocol());
   }

   private void choose() {
      questions.server(workspace.activeSide(), known, this::problem, this::connectTo, this::forget);
   }

   private void connectTo(String text, String keyFile) {
      Server.parse(text).ifPresent(server -> connect(server, path(keyFile)));
   }

   private Optional<String> problem(String text, String keyFile) {
      Optional<Server> server = Server.parse(text);
      if (server.isEmpty()) return Optional.of("Enter it as user@host or ftp://user@host");
      if (keyFile.isBlank()) return Optional.empty();
      if (server.get().protocol() != Protocol.SFTP) return Optional.of("FTP does not use key files");
      return path(keyFile).isPresent() ? Optional.empty() : Optional.of("This is not the path of a file");
   }

   /// Explorer copies paths in quotes.
   private Optional<Path> path(String typed) {
      String text = typed.replace("\"", "").strip();
      if (text.startsWith("~/") || text.startsWith("~\\")) text = text.substring(2);
      try {
         return text.isEmpty() ? Optional.empty() : Optional.of(localHome.resolve(text));
      } catch (InvalidPathException e) {
         return Optional.empty();
      }
   }

   private void forget(Server server) {
      known = known.stream()
            .filter(s -> !s.equals(server))
            .toList();
      keyFiles.remove(server);
      if (server.protocol() != Protocol.SFTP) io.execute(() -> forgetPassword(server));
   }

   private void forgetPassword(Server server) {
      try {
         passwords.forget(server);
      } catch (IOException | RuntimeException e) {
         ui.execute(() -> prompts.notice(workspace.activeSide(), "The saved password could not be removed",
               message(e)));
      }
   }

   private void failed(Attempt attempt, Exception reason) {
      attempt.hideBusy();
      if (!attempt.cancelled) {
         prompts.notice(attempt.side, "No connection to " + attempt.server.host(), message(reason));
      }
   }

   private void connected(Attempt attempt, Connected result) {
      attempt.hideBusy();
      FileSystem files = result.home().getFileSystem();
      if (attempt.cancelled) {
         if (!connected.containsKey(files)) io.execute(() -> of(result.server()).disconnect(result.server()));
         return;
      }
      connected.put(files, result.server());
      sources.add(files, result.source());
      List<Server> latestFirst = new ArrayList<>(known);
      latestFirst.addFirst(result.server());
      setKnown(latestFirst);
      if (!result.byPassword()) attempt.keyFile.ifPresent(file -> keyFiles.put(result.server(), file));
      workspace.panel(attempt.side).navigate(result.home());
      if (result.byPassword()) offerToRemember(attempt);
   }

   private void offerToRemember(Attempt attempt) {
      if (attempt.server.protocol() == Protocol.SFTP) offerKey(attempt.side, attempt.server);
      else if (attempt.typed != null) io.execute(() -> offerSaving(attempt.side, attempt.server, attempt.typed));
   }

   private void offerSaving(Side side, Server server, String password) {
      if (!passwords.available()) return;
      Question question = new Question("Save the password on this computer?", "It goes to the other saved passwords of "
            + "your account, and is used the next time you connect to " + server.host() + ".", "Save", "Not now");
      Runnable save = () -> save(side, server, password);
      ui.execute(() -> questions.ask(side, question, false, yes -> onYes(yes, save)));
   }

   private void onYes(boolean yes, Runnable action) {
      if (yes) io.execute(action);
   }

   private void save(Side side, Server server, String password) {
      try {
         passwords.save(server, password);
      } catch (IOException | RuntimeException e) {
         ui.execute(() -> prompts.notice(side, "The password could not be saved", message(e)));
      }
   }

   private void offerKey(Side side, Server server) {
      String title = "Sign in without a password from now on?";
      if (keys.hasKey()) {
         Question question = new Question(title, server.host() + " will accept the key file of this computer.",
               "Set up", "Not now");
         questions.ask(side, question, false, yes -> setUpKey(side, server, yes ? Optional.of("") : Optional.empty()));
      } else {
         Question question = new Question(title, "Makes a key file on this computer that opens " + server.host() + ".",
               "Set up", "Not now");
         questions.secret(side, question, "Passphrase for the key file, or leave empty",
               answer -> setUpKey(side, server, answer));
      }
   }

   /// An empty text stands for no passphrase, no text for a refusal.
   private void setUpKey(Side side, Server server, Optional<String> answer) {
      answer.ifPresent(text -> io.execute(() -> setUpKeyNow(side, server, text)));
   }

   private void setUpKeyNow(Side side, Server server, String passphrase) {
      try {
         keys.setUpKey(server, Optional.of(passphrase).filter(p -> !p.isEmpty()));
         ui.execute(() -> prompts.success(side, "Done", server.host() + " no longer needs the password"));
      } catch (IOException | RuntimeException e) {
         ui.execute(() -> prompts.notice(side, "The key file could not be set up",
               message(e) + "\nThe password still works"));
      }
   }

   private void disconnect() {
      FileSystem files = workspace.active().location().getFileSystem();
      for (Side side : Side.values()) {
         workspace.panel(side).leave(files, localHome);
      }
      sources.remove(files);
      Server server = connected.remove(files);
      io.execute(() -> of(server).disconnect(server));
   }

   private static String message(Exception e) {
      return e.getMessage() == null ? e.toString() : e.getMessage();
   }

   /// While nothing has to be asked, the panel says that it is connecting.
   private final class Attempt implements SignIn {

      private final Side side;
      private final Server server;
      private final Optional<Path> keyFile;
      private volatile boolean cancelled;
      private volatile String typed;
      private Runnable hide;

      Attempt(Side side, Server server, Optional<Path> keyFile) {
         this.side = side;
         this.server = server;
         this.keyFile = keyFile;
      }

      @Override
      public boolean trusts(Server unknown, String fingerprint) {
         Question question = new Question("Is this the right server?", unknown.host()
               + " is new here. Its fingerprint is\n" + fingerprint + "\nCompare it if you can.", "Trust it", "Cancel");
         return await(answer -> questions.ask(side, question, true, answer::complete));
      }

      @Override
      public boolean unencrypted(Server account) {
         Question question = new Question("Connect without encryption?", account.host() + " offers none. Others on the "
               + "network can read " + (account.anonymous() ? "" : "the password and ") + "every file.",
               "Take the risk", "Cancel");
         return await(answer -> questions.ask(side, question, true, answer::complete));
      }

      @Override
      public Optional<String> password(Server account, boolean again) {
         if (!again && account.protocol() != Protocol.SFTP) {
            Optional<String> saved = passwords.find(account);
            if (saved.isPresent()) return saved;
         }
         String detail = keyFile.map(file -> "It did not open with " + file.getFileName() + ".").orElse("");
         Optional<String> answer = secret("Password of " + account.user() + " on " + account.host(),
               again ? REFUSED : detail, "Cancel");
         typed = answer.orElse(null);
         return answer;
      }

      @Override
      public Optional<Path> keyFile(Server account) {
         return keyFile;
      }

      @Override
      public Optional<String> passphrase(String name, boolean again) {
         return secret("Passphrase of " + name, again ? REFUSED : "", "Go on without it");
      }

      private Optional<String> secret(String title, String detail, String refuse) {
         Question question = new Question(title, detail, "OK", refuse);
         return await(answer -> questions.secret(side, question, "", answer::complete));
      }

      private <T> T await(Consumer<CompletableFuture<T>> question) {
         CompletableFuture<T> answer = new CompletableFuture<>();
         ui.execute(() -> show(question, answer));
         try {
            T result = answer.get();
            ui.execute(this::showBusy);
            return result;
         } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new CancellationException();
         } catch (ExecutionException e) {
            throw new IllegalStateException(e);
         }
      }

      private <T> void show(Consumer<CompletableFuture<T>> question, CompletableFuture<T> answer) {
         hideBusy();
         if (cancelled) answer.cancel(false);
         else question.accept(answer);
      }

      void showBusy() {
         if (hide == null && !cancelled) hide = questions.busy(side, "Connecting to " + server.host(), this::cancel);
      }

      void hideBusy() {
         if (hide != null) {
            hide.run();
            hide = null;
         }
      }

      private void cancel() {
         cancelled = true;
         hide = null;
      }
   }
}
