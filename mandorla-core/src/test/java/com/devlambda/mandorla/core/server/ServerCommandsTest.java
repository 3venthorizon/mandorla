package com.devlambda.mandorla.core.server;

import com.devlambda.mandorla.core.command.CommandRegistry;
import com.devlambda.mandorla.core.command.DefaultCommands;
import com.devlambda.mandorla.core.fs.FileEntry;
import com.devlambda.mandorla.core.fs.FileSource;
import com.devlambda.mandorla.core.fs.FileSources;
import com.devlambda.mandorla.core.fs.NioFileSource;
import com.devlambda.mandorla.core.fs.UnixAttributes;
import com.devlambda.mandorla.core.operation.AttributeChange;
import com.devlambda.mandorla.core.operation.Conflict;
import com.devlambda.mandorla.core.operation.Decision;
import com.devlambda.mandorla.core.operation.Prompts;
import com.devlambda.mandorla.core.panel.PanelModel;
import com.devlambda.mandorla.core.panel.Places;
import com.devlambda.mandorla.core.panel.Side;
import com.devlambda.mandorla.core.panel.Workspace;
import com.google.common.jimfs.Configuration;
import com.google.common.jimfs.Jimfs;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.FileSystem;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ServerCommandsTest {

   private static final Executor DIRECT = Runnable::run;
   private static final Server WEB = new Server("amy", "web01", 22);
   private static final Server NAS = new Server(Protocol.FTP, "amy", "nas", 21);

   private final FileSystem local = Jimfs.newFileSystem(Configuration.unix());
   private final FileSystem remote = Jimfs.newFileSystem(Configuration.unix());
   private final Path home = Files.createDirectories(local.getPath("/home"));
   private final FileSources sources = new FileSources(new NioFileSource(local));
   private final Workspace workspace = new Workspace(new PanelModel(sources, DIRECT, DIRECT),
         new PanelModel(sources, DIRECT, DIRECT));
   private final Places places = new Places(workspace);
   private final FakeServers servers = new FakeServers();
   private final FakePasswords passwords = new FakePasswords();
   private final Answers answers = new Answers();
   private final ServerCommands commands = new ServerCommands(Map.of(Protocol.SFTP, servers, Protocol.FTP,
         servers), servers, passwords, sources, workspace, answers, answers, home,
         DIRECT, DIRECT);
   private final CommandRegistry registry = DefaultCommands.create(Path::toString);
   private boolean idle = true;

   ServerCommandsTest() throws IOException {
      Files.createDirectories(remote.getPath("/home/amy"));
      commands.install(registry, () -> idle);
      DefaultCommands.install(registry, places);
      workspace.panel(Side.LEFT).navigate(home);
      workspace.panel(Side.RIGHT).navigate(home);
   }

   @Test
   void opensTheServerAndOffersAKey() {
      answers.typed.add("secret");
      answers.typed.add("");
      answers.server = "amy@web01";
      run(DefaultCommands.CONNECT);
      assertEquals(remote.getPath("/home/amy"), workspace.active().location());
      assertEquals(List.of("password", "Passphrase for the key file, or leave empty", "Done"), answers.log);
      assertEquals(Optional.empty(), servers.passphrase);
      assertEquals(List.of(WEB), commands.known());
      assertEquals(2, sources.roots().size());
      assertEquals(0, answers.busy);
   }

   @Test
   void remembersTheKeyFileThatOpenedAServer() {
      answers.server = "amy@web01";
      answers.keyFile = "\"~/keys/deploy\"";
      run(DefaultCommands.CONNECT);
      assertEquals(Map.of(), commands.keyFiles());

      servers.byPassword = false;
      run(DefaultCommands.CONNECT);
      Path deploy = home.resolve("keys/deploy");
      assertEquals(Map.of(WEB, deploy), commands.keyFiles());
      commands.connect(WEB);
      assertEquals(Optional.of(deploy), servers.keyFile);

      answers.forget = WEB;
      run(DefaultCommands.CONNECT);
      assertEquals(Map.of(), commands.keyFiles());
   }

   @Test
   void favouritesAndRecentFoldersStayOnThisComputer() {
      connect();
      assertFalse(registry.find(DefaultCommands.FAVOURITE).orElseThrow().isEnabled(workspace));
      assertEquals(List.of(home), places.recent());
   }

   @Test
   void disconnectingReturnsBothPanels() throws IOException {
      Path other = Files.createDirectories(local.getPath("/other"));
      workspace.active().navigate(other);
      connect();
      workspace.inactive().navigate(remote.getPath("/"));
      workspace.active().navigate(remote.getPath("/home"));
      idle = false;
      run(DefaultCommands.DISCONNECT);
      assertTrue(workspace.active().remote());
      idle = true;
      run(DefaultCommands.DISCONNECT);
      assertEquals(other, workspace.active().location());
      assertEquals(home, workspace.inactive().location());
      workspace.active().back();
      assertEquals(home, workspace.active().location());
      assertEquals(1, sources.roots().size());
      assertEquals(List.of(WEB), servers.disconnected);
   }

   @Test
   void givingUpAndFailingLeaveThePanelAlone() {
      commands.connect(WEB);
      assertEquals(List.of("password"), answers.log);
      servers.failure = new IOException("Nobody there");
      commands.connect(WEB);
      assertEquals(List.of("password", "No connection to web01: Nobody there"), answers.log);
      assertEquals(home, workspace.active().location());
      assertEquals(List.of(), commands.known());
      assertEquals(0, answers.busy);
   }

   @Test
   void savesAnFtpPasswordAndUsesItNextTime() {
      answers.typed.add("secret");
      commands.connect(NAS);
      assertEquals(List.of("password", "Save the password on this computer?"), answers.log);
      assertEquals(Map.of(NAS, "secret"), passwords.saved);
      commands.connect(NAS);
      assertEquals(2, answers.log.size());
   }

   @Test
   void asksWhenTheSavedPasswordIsRefused() {
      passwords.saved.put(NAS, "old");
      answers.typed.add("secret");
      commands.connect(NAS);
      assertEquals(List.of("password", "Save the password on this computer?"), answers.log);
      assertEquals(Map.of(NAS, "secret"), passwords.saved);
   }

   @Test
   void savesNothingUnasked() {
      answers.agree = false;
      answers.typed.addAll(List.of("secret", "secret"));
      commands.connect(NAS);
      assertEquals(Map.of(), passwords.saved);
      passwords.available = false;
      commands.connect(NAS);
      assertEquals(List.of("password", "Save the password on this computer?", "password"), answers.log);
   }

   @Test
   void forgettingAServerRemovesItsPassword() {
      passwords.saved.put(NAS, "secret");
      commands.connect(NAS);
      answers.server = "nonsense";
      answers.forget = NAS;
      run(DefaultCommands.CONNECT);
      assertEquals(List.of(), commands.known());
      assertEquals(Map.of(), passwords.saved);
   }

   @Test
   void asksBeforeConnectingWithoutEncryption() {
      servers.unencrypted = true;
      answers.agree = false;
      passwords.saved.put(NAS, "secret");
      commands.connect(NAS);
      assertEquals(List.of("Connect without encryption?"), answers.log);
      assertFalse(workspace.active().remote());
      assertEquals(0, answers.busy);
   }

   private void connect() {
      servers.byPassword = false;
      commands.connect(WEB);
      assertTrue(workspace.active().remote());
   }

   private void run(String id) {
      registry.find(id).orElseThrow().run(workspace);
   }

   private final class FakeServers implements Servers, KeySetup {

      private final List<Server> disconnected = new ArrayList<>();
      private boolean byPassword = true;
      private boolean unencrypted;
      private Optional<String> passphrase;
      private IOException failure;
      private Optional<Path> keyFile;

      @Override
      public Connected connect(Server server, SignIn questions) throws IOException {
         keyFile = questions.keyFile(server);
         if (failure != null) throw failure;
         if (unencrypted && !questions.unencrypted(server)) throw new CancellationException();
         boolean again = false;
         while (byPassword && !"secret".equals(questions.password(server, again)
               .orElseThrow(CancellationException::new))) {
            again = true;
         }
         return new Connected(server, new RemoteSource(), remote.getPath("/home/amy"), byPassword);
      }

      @Override
      public void disconnect(Server server) {
         disconnected.add(server);
      }

      @Override
      public boolean hasKey() {
         return false;
      }

      @Override
      public void setUpKey(Server server, Optional<String> chosen) {
         passphrase = chosen;
      }
   }

   private static final class FakePasswords implements Passwords {

      private final Map<Server, String> saved = new HashMap<>();
      private boolean available = true;

      @Override
      public boolean available() {
         return available;
      }

      @Override
      public Optional<String> find(Server server) {
         return Optional.ofNullable(saved.get(server));
      }

      @Override
      public void save(Server server, String password) {
         saved.put(server, password);
      }

      @Override
      public void forget(Server server) {
         saved.remove(server);
      }
   }

   private final class RemoteSource implements FileSource {

      private final FileSource files = new NioFileSource(remote);

      @Override
      public List<FileEntry> list(Path directory) throws IOException {
         return files.list(directory);
      }

      @Override
      public List<Path> roots() {
         return files.roots();
      }

      @Override
      public Optional<Space> space(Path path) {
         return Optional.empty();
      }

      @Override
      public boolean remote(Path path) {
         return true;
      }
   }

   /// Types what is in `typed`, and refuses when there is nothing left.
   private static final class Answers implements ServerPrompts, Prompts {

      private final Deque<String> typed = new ArrayDeque<>();
      private final List<String> log = new ArrayList<>();
      private String server;
      private String keyFile = "";
      private Server forget;
      private int busy;
      private boolean agree = true;

      @Override
      public void server(Side side, List<Server> known, BiFunction<String, String, Optional<String>> problem,
            BiConsumer<String, String> chosen, Consumer<Server> forgotten) {
         assertTrue(problem.apply("web01", "").isPresent());
         assertTrue(problem.apply("ftp://amy@nas", "deploy").isPresent());
         assertTrue(problem.apply("amy@web01", "deploy").isEmpty());
         chosen.accept(server, keyFile);
         if (forget != null) forgotten.accept(forget);
      }

      @Override
      public void ask(Side side, Question question, boolean careful, Consumer<Boolean> answer) {
         log.add(question.title());
         answer.accept(agree);
      }

      @Override
      public void secret(Side side, Question question, String hint, Consumer<Optional<String>> answer) {
         log.add(hint.isEmpty() ? "password" : hint);
         answer.accept(Optional.ofNullable(typed.poll()));
      }

      @Override
      public Runnable busy(Side side, String title, Runnable cancelled) {
         busy++;
         return () -> busy--;
      }

      @Override
      public void name(Side side, String title, String initial, Function<String, Optional<String>> problem,
            Consumer<String> accepted) {
         throw new AssertionError();
      }

      @Override
      public void confirm(Side side, String question, String detail, String action, Runnable accepted) {
         throw new AssertionError();
      }

      @Override
      public void confirmPermanent(Side side, String question, String detail, String action, Runnable accepted) {
         throw new AssertionError();
      }

      @Override
      public void permissions(Side side, String title, List<UnixAttributes> current,
            Consumer<AttributeChange> accepted) {
         throw new AssertionError();
      }

      @Override
      public void modified(Side side, String title, Instant current, Consumer<Instant> accepted) {
         throw new AssertionError();
      }

      @Override
      public void notice(Side side, String title, String detail) {
         log.add(title + ": " + detail);
      }

      @Override
      public void success(Side side, String title, String detail) {
         log.add(title);
      }

      @Override
      public void conflict(Side side, Conflict conflict, CompletableFuture<Decision> answer) {
         throw new AssertionError();
      }
   }
}
