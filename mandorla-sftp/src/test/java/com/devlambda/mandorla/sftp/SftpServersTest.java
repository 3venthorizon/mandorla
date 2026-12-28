package com.devlambda.mandorla.sftp;

import com.devlambda.mandorla.core.fs.FileEntry;
import com.devlambda.mandorla.core.operation.Decision.Choice;
import com.devlambda.mandorla.core.operation.Job;
import com.devlambda.mandorla.core.panel.Side;
import com.devlambda.mandorla.core.server.Servers.Connected;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CancellationException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SftpServersTest {

   @TempDir
   private Path temporary;
   private Path ssh;
   private Path here;
   private TestServer server;
   private SftpServers servers;

   @BeforeEach
   void start() throws IOException {
      ssh = temporary.resolve("ssh");
      here = Files.createDirectories(temporary.resolve("here"));
      server = new TestServer(temporary.resolve("server"));
      servers = new SftpServers(ssh);
   }

   @AfterEach
   void stop() throws IOException {
      servers.close();
      server.close();
   }

   @Test
   void asksOnlyWhatItHasTo() throws IOException {
      Answers first = new Answers("wrong", "secret");
      assertTrue(servers.connect(server.as("amy"), first).byPassword());
      assertEquals(List.of("trust", "password", "password again"), first.asked);

      Answers connected = new Answers();
      assertFalse(servers.connect(server.as("amy"), connected).byPassword());
      assertEquals(List.of(), connected.asked);

      servers.disconnect(server.as("amy"));
      Answers second = new Answers("secret");
      servers.connect(server.as("amy"), second);
      assertEquals(List.of("password"), second.asked);
   }

   @Test
   void anUnknownServerGetsNothingUnlessTrusted() {
      Answers answers = new Answers("secret");
      answers.trust = false;
      assertThrows(CancellationException.class, () -> servers.connect(server.as("amy"), answers));
      assertEquals(List.of("trust"), answers.asked);
      assertFalse(Files.exists(ssh.resolve("known_hosts")));
   }

   @Test
   void aServerWithAnotherKeyIsRefused() throws IOException {
      connect("amy");
      servers.close();
      server.stop();
      server.useHostKeys(TestServer.key("EC", 256));
      server.start();
      Answers answers = new Answers("secret");
      IOException refusal = assertThrows(IOException.class, () -> servers.connect(server.as("amy"), answers));
      assertTrue(refusal.getMessage().contains("another key than before"), refusal.getMessage());
      assertEquals(List.of(), answers.asked);
   }

   @Test
   void theKnownKindOfHostKeyIsAskedForFirst() throws IOException {
      KeyPair old = TestServer.key("RSA", 2048);
      server.useHostKeys(old);
      connect("amy");
      servers.disconnect(server.as("amy"));
      server.useHostKeys(TestServer.key("EC", 256), old);
      Answers answers = new Answers("secret");
      servers.connect(server.as("amy"), answers);
      assertEquals(List.of("password"), answers.asked);
   }

   @Test
   void copiesBothWaysAndUndoes() throws IOException {
      Path home = connect("amy").home();
      Files.createDirectories(here.resolve("dir/sub"));
      byte[] big = new byte[3_000_000];
      big[2_999_999] = 7;
      Files.write(here.resolve("dir/sub/big.bin"), big);
      Files.writeString(here.resolve("dir/ünï ' $(x).txt"), "text");
      Jobs jobs = new Jobs(Choice.REPLACE);

      assertEquals(List.of(), jobs.run(Job.copy(Side.LEFT, List.of(here.resolve("dir")), home)));
      assertEquals(-1, Files.mismatch(here.resolve("dir/sub/big.bin"), server.folder().resolve("dir/sub/big.bin")));
      assertEquals("text", Files.readString(server.folder().resolve("dir/ünï ' $(x).txt")));

      Path back = Files.createDirectories(here.resolve("back"));
      assertEquals(List.of(), jobs.run(Job.move(Side.RIGHT, List.of(home.resolve("dir")), back)));
      assertEquals(-1, Files.mismatch(here.resolve("dir/sub/big.bin"), back.resolve("dir/sub/big.bin")));
      assertFalse(Files.exists(server.folder().resolve("dir")));
   }

   @Test
   void replacesRenamesAndDeletesOnTheServer() throws IOException {
      Path home = connect("amy").home();
      Files.createDirectories(server.folder().resolve("a/inner"));
      Files.createDirectories(server.folder().resolve("b"));
      Files.writeString(server.folder().resolve("a/x.txt"), "new");
      Files.writeString(server.folder().resolve("b/x.txt"), "old");
      Jobs jobs = new Jobs(Choice.REPLACE);
      assertEquals(List.of(), jobs.run(Job.copy(Side.LEFT, List.of(home.resolve("a/x.txt")), home.resolve("b"))));
      assertEquals("new", Files.readString(server.folder().resolve("b/x.txt")));
      assertEquals(List.of("x.txt: This name already exists"), jobs.run(Job.rename(Side.LEFT,
            home.resolve("a/x.txt"), "inner")));
      assertEquals(List.of(), jobs.run(Job.rename(Side.LEFT, home.resolve("a/x.txt"), "y.txt")));
      assertEquals(List.of("inner: This name already exists"), jobs.run(Job.newFolder(Side.LEFT, home.resolve("a"),
            "inner")));
      assertEquals(List.of("a: A folder cannot be placed inside itself"), jobs.run(Job.copy(Side.LEFT,
            List.of(home.resolve("a")), home.resolve("a/inner"))));
      assertEquals(List.of(), jobs.run(Job.delete(Side.LEFT, List.of(home.resolve("a"), home.resolve("b")))));
      assertEquals(List.of(), names(home));
   }

   @Test
   void copiesBetweenTwoServers() throws IOException {
      try (TestServer other = new TestServer(temporary.resolve("other"))) {
         Path from = connect("amy").home();
         Path to = servers.connect(other.as("amy"), new Answers("secret")).home();
         Files.writeString(server.folder().resolve("x.txt"), "1");
         assertEquals(List.of(), new Jobs(Choice.SKIP).run(Job.move(Side.LEFT, List.of(from.resolve("x.txt")), to)));
         assertEquals("1", Files.readString(other.folder().resolve("x.txt")));
         assertEquals(List.of(), names(from));
      }
   }

   /// Replacing a file with itself and then deleting the original would lose it.
   @Test
   void theSameServerIsRecognizedByItsKey() throws IOException {
      Files.createDirectories(server.folder().resolve("dir/inner"));
      Files.writeString(server.folder().resolve("x.txt"), "1");
      Path amy = connect("amy").home();
      Path root = connect("root").home();
      Jobs jobs = new Jobs(Choice.REPLACE);
      assertEquals(List.of("x.txt: Already in this folder"),
            jobs.run(Job.move(Side.LEFT, List.of(amy.resolve("x.txt")), root)));
      assertEquals(List.of("dir: A folder cannot be placed inside itself"),
            jobs.run(Job.copy(Side.LEFT, List.of(amy.resolve("dir")), root.resolve("dir/inner"))));
      assertEquals("1", Files.readString(server.folder().resolve("x.txt")));
   }

   @Test
   void aLostConnectionIsMadeAgain() throws IOException {
      Connected connected = connect("amy");
      Files.writeString(server.folder().resolve("x.txt"), "1");
      server.stop();
      String message = assertThrows(IOException.class, () -> connected.source().list(connected.home())).getMessage();
      assertEquals("The connection to 127.0.0.1 was lost", message);
      server.start();
      SshConnection connection = ((RemoteFileSystem) connected.home().getFileSystem()).connection();
      connection.open(Credentials.of("secret"));
      server.stop();
      server.start();
      assertEquals(List.of("x.txt"), names(connected.home()));
   }

   @Test
   void afterDisconnectingNothingSignsInAgain() throws IOException {
      Connected connected = connect("amy");
      servers.disconnect(server.as("amy"));
      assertEquals("Not connected to 127.0.0.1",
            assertThrows(IOException.class, () -> connected.source().list(connected.home())).getMessage());
   }

   @Test
   void aKeyFileReplacesThePassword() throws IOException {
      Files.createDirectories(server.folder().resolve(".ssh"));
      Files.writeString(server.folder().resolve(".ssh/authorized_keys"), "# without a line end");
      connect("amy");
      assertFalse(servers.hasKey());
      servers.setUpKey(server.as("amy"), Optional.empty());
      assertTrue(servers.hasKey());
      servers.setUpKey(server.as("amy"), Optional.empty());
      assertEquals(2, Files.readAllLines(server.folder().resolve(".ssh/authorized_keys")).size());
      servers.close();

      servers = new SftpServers(ssh);
      Answers answers = new Answers();
      assertFalse(servers.connect(server.as("amy"), answers).byPassword());
      assertEquals(List.of(), answers.asked);
   }

   @Test
   void aProtectedKeyFileNeedsItsPassphraseOnce() throws IOException {
      connect("amy");
      servers.setUpKey(server.as("amy"), Optional.of("open sesame"));
      servers.close();

      servers = new SftpServers(ssh);
      Answers answers = new Answers("wrong", "open sesame");
      assertFalse(servers.connect(server.as("amy"), answers).byPassword());
      assertEquals(List.of("passphrase", "passphrase again"), answers.asked);
      servers.disconnect(server.as("amy"));
      Answers second = new Answers();
      servers.connect(server.as("amy"), second);
      assertEquals(List.of(), second.asked);
   }

   @Test
   void aChosenKeyFileOpensTheServer() throws IOException {
      Path key = acceptedKey(Optional.empty());
      Answers answers = new Answers();
      answers.keyFile = Optional.of(key);
      assertFalse(servers.connect(server.as("amy"), answers).byPassword());
      assertEquals(List.of("trust"), answers.asked);
   }

   @Test
   void aChosenKeyFileMayBeProtected() throws IOException {
      Path key = acceptedKey(Optional.of("open sesame"));
      Answers answers = new Answers("wrong", "open sesame");
      answers.keyFile = Optional.of(key);
      assertFalse(servers.connect(server.as("amy"), answers).byPassword());
      assertEquals(List.of("passphrase", "passphrase again", "trust"), answers.asked);
   }

   @Test
   void withoutAnAcceptedKeyFileThePasswordIsAskedFor() throws IOException {
      Path key = acceptedKey(Optional.empty());
      Files.delete(server.folder().resolve(".ssh/authorized_keys"));
      Answers answers = new Answers("secret");
      answers.keyFile = Optional.of(key);
      assertTrue(servers.connect(server.as("amy"), answers).byPassword());
      assertEquals(List.of("trust", "password"), answers.asked);
   }

   @Test
   void saysWhatIsWrongWithAChosenKeyFile() throws IOException {
      Path key = acceptedKey(Optional.empty());
      Path open = key.resolveSibling(key.getFileName() + ".pub");
      assertEquals(open.getFileName() + " is not a private key that SSH can use", refusal(open));
      Path missing = here.resolve("missing");
      assertEquals("There is no key file " + missing, refusal(missing));
   }

   private String refusal(Path keyFile) {
      Answers answers = new Answers("secret");
      answers.keyFile = Optional.of(keyFile);
      return assertThrows(IOException.class, () -> servers.connect(server.as("amy"), answers)).getMessage();
   }

   /// Outside the `.ssh` folder, under a name that nothing looks for.
   private Path acceptedKey(Optional<String> passphrase) throws IOException {
      KeyPair key = new KeyFiles(here).create(passphrase);
      Path accepted = Files.createDirectories(server.folder().resolve(".ssh")).resolve("authorized_keys");
      Files.writeString(accepted, KeyFiles.publicLine(key) + "\n");
      Files.move(here.resolve(KeyFiles.OWN + ".pub"), here.resolve("deploy.pub"));
      return Files.move(here.resolve(KeyFiles.OWN), here.resolve("deploy"));
   }

   @Test
   void saysWhyThereIsNoConnection() throws IOException {
      server.stop();
      IOException refused = assertThrows(IOException.class, () -> servers.connect(server.as("amy"), new Answers()));
      assertTrue(refused.getMessage().contains("refused"), refused.getMessage());
      server.start();
   }

   @Test
   void quotesForTheShell() {
      assertEquals("'a b'", ChangeOwner.quote("a b"));
      assertEquals("'it'\\''s $(id) `x` '\\\\''", ChangeOwner.quote("it's $(id) `x` \\"));
   }

   private Connected connect(String user) throws IOException {
      return servers.connect(server.as(user), new Answers("secret"));
   }

   private static List<String> names(Path directory) throws IOException {
      RemoteFileSource source = new RemoteFileSource((RemoteFileSystem) directory.getFileSystem(), () -> "");
      return source.list(directory).stream()
            .map(FileEntry::name)
            .sorted()
            .toList();
   }
}
