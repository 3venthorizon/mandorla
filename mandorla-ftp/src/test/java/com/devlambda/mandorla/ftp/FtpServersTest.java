package com.devlambda.mandorla.ftp;

import com.devlambda.mandorla.core.fs.FileEntry;
import com.devlambda.mandorla.core.operation.Decision.Choice;
import com.devlambda.mandorla.core.operation.Job;
import com.devlambda.mandorla.core.panel.Side;
import com.devlambda.mandorla.core.server.Protocol;
import com.devlambda.mandorla.core.server.Server;
import com.devlambda.mandorla.core.server.Servers.Connected;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CancellationException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FtpServersTest {

   @TempDir
   private static Path shared;
   private static Path certificate;

   @TempDir
   private Path temporary;
   private Path here;
   private Path known;
   private TestServer server;
   private FtpServers servers;

   @BeforeAll
   static void makeCertificate() throws IOException {
      certificate = TestServer.certificate(shared.resolve("one.jks"));
   }

   @BeforeEach
   void start() throws IOException {
      here = Files.createDirectories(temporary.resolve("here"));
      known = temporary.resolve("settings/known_certificates");
      server = new TestServer(temporary.resolve("there"), Protocol.FTP, certificate);
      servers = new FtpServers(known);
   }

   @AfterEach
   void stop() {
      servers.close();
      server.close();
   }

   @Test
   void asksOnlyWhatItHasTo() throws IOException {
      Answers answers = new Answers("wrong", "secret");
      assertTrue(servers.connect(server.as("amy"), answers).byPassword());
      assertEquals(List.of("trust", "password", "password again"), answers.asked);
      assertFalse(servers.connect(server.as("amy"), answers).byPassword());
      assertEquals(3, answers.asked.size());
      servers.disconnect(server.as("amy"));
      assertThrows(CancellationException.class, () -> servers.connect(server.as("amy"), answers));
      assertEquals("password", answers.asked.getLast());
      assertFalse(Files.readString(known).contains("secret"));
   }

   @Test
   void everybodyNeedsNoPassword() throws IOException {
      Answers answers = new Answers();
      assertFalse(servers.connect(server.as(Server.ANONYMOUS), answers).byPassword());
      assertEquals(List.of("trust"), answers.asked);
   }

   @Test
   void anUnknownServerGetsNothingUnlessTrusted() {
      Answers answers = new Answers("secret");
      answers.trust = false;
      assertThrows(CancellationException.class, () -> servers.connect(server.as("amy"), answers));
      assertEquals(List.of("trust"), answers.asked);
      assertFalse(Files.exists(known));
   }

   @Test
   void aServerWithAnotherCertificateIsRefused() throws IOException {
      connect("amy");
      servers.disconnect(server.as("amy"));
      server.stop();
      server.useCertificate(TestServer.certificate(temporary.resolve("two.jks")));
      server.start();
      Answers answers = new Answers("secret");
      String message = assertThrows(IOException.class, () -> servers.connect(server.as("amy"), answers)).getMessage();
      assertTrue(message.startsWith("It shows another certificate than before"), message);
      assertEquals(List.of(), answers.asked);
   }

   @Test
   void encryptionThatDisappearsIsNoticed() throws IOException {
      connect("amy");
      servers.disconnect(server.as("amy"));
      server.stop();
      server.useCertificate(null);
      server.start();
      Answers answers = new Answers("secret");
      String message = assertThrows(IOException.class, () -> servers.connect(server.as("amy"), answers)).getMessage();
      assertTrue(message.startsWith("It offered encryption before"), message);
      assertEquals(List.of(), answers.asked);
   }

   @Test
   void asksBeforeSendingAPasswordUnencrypted() throws IOException {
      try (TestServer open = new TestServer(temporary.resolve("open"), Protocol.FTP, null)) {
         Answers refusing = new Answers("secret");
         refusing.trust = false;
         assertThrows(CancellationException.class, () -> servers.connect(open.as("amy"), refusing));
         assertEquals(List.of("unencrypted"), refusing.asked);
         Answers answers = new Answers("secret", "secret");
         Path home = servers.connect(open.as("amy"), answers).home();
         Files.writeString(here.resolve("x.txt"), "1");
         assertEquals(List.of(), new Jobs(Choice.SKIP).run(Job.copy(Side.LEFT, List.of(here.resolve("x.txt")), home)));
         assertEquals("1", Files.readString(open.folder().resolve("x.txt")));
         servers.disconnect(open.as("amy"));
         servers.connect(open.as("amy"), answers);
         assertEquals(List.of("unencrypted", "password", "password"), answers.asked);
      }
   }

   @Test
   void encryptsFromTheStart() throws IOException {
      try (TestServer early = new TestServer(temporary.resolve("early"), Protocol.FTPS, certificate)) {
         Files.writeString(early.folder().resolve("x.txt"), "1");
         Path home = servers.connect(early.as("amy"), new Answers("secret")).home();
         assertEquals("1", read(home.resolve("x.txt")));
      }
   }

   @Test
   void copiesBothWaysAndMoves() throws IOException {
      Path home = connect("amy").home();
      Files.createDirectories(here.resolve("dir/sub/empty"));
      byte[] big = new byte[3_000_000];
      big[2_999_999] = 7;
      Files.write(here.resolve("dir/sub/big.bin"), big);
      Files.writeString(here.resolve("dir/ünï ' $(x) [1].txt"), "text");
      Files.writeString(here.resolve("dir/nothing"), "");
      FileTime time = FileTime.from(Instant.parse("2021-02-03T04:05:06Z"));
      Files.setLastModifiedTime(here.resolve("dir/sub/big.bin"), time);
      Jobs jobs = new Jobs(Choice.REPLACE);

      assertEquals(List.of(), jobs.run(Job.copy(Side.LEFT, List.of(here.resolve("dir")), home)));
      assertEquals(-1, Files.mismatch(here.resolve("dir/sub/big.bin"), server.folder().resolve("dir/sub/big.bin")));
      assertEquals("text", Files.readString(server.folder().resolve("dir/ünï ' $(x) [1].txt")));
      assertEquals(time, Files.getLastModifiedTime(server.folder().resolve("dir/sub/big.bin")));
      assertEquals(time, Files.getLastModifiedTime(home.resolve("dir/sub/big.bin")));

      Path back = Files.createDirectories(here.resolve("back"));
      assertEquals(List.of(), jobs.run(Job.move(Side.RIGHT, List.of(home.resolve("dir")), back)));
      assertEquals(-1, Files.mismatch(here.resolve("dir/sub/big.bin"), back.resolve("dir/sub/big.bin")));
      assertTrue(Files.isDirectory(back.resolve("dir/sub/empty")));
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
      assertEquals(List.of(), jobs.run(Job.move(Side.LEFT, List.of(home.resolve("a/y.txt")), home.resolve("b"))));
      assertEquals("new", Files.readString(server.folder().resolve("b/y.txt")));
      assertEquals(List.of(), jobs.run(Job.delete(Side.LEFT, List.of(home.resolve("a"), home.resolve("b")))));
      assertEquals(List.of(), names(home));
   }

   @Test
   void copiesBetweenTwoServers() throws IOException {
      try (TestServer other = new TestServer(temporary.resolve("other"), Protocol.FTP, certificate)) {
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
   void theSameFileIsRecognizedInTwoAccounts() throws IOException {
      Files.writeString(server.folder().resolve("x.txt"), "1");
      Path amy = connect("amy").home();
      Path root = connect("root").home();
      assertEquals(List.of("x.txt: Already in this folder"),
            new Jobs(Choice.REPLACE).run(Job.move(Side.LEFT, List.of(amy.resolve("x.txt")), root)));
      assertEquals("1", Files.readString(server.folder().resolve("x.txt")));
   }

   @Test
   void readsAPartAndGoesOn() throws IOException {
      Path home = connect("amy").home();
      Files.write(server.folder().resolve("big.bin"), new byte[20_000_000]);
      for (int i = 0; i < 10; i++) {
         try (InputStream in = Files.newInputStream(home.resolve("big.bin"))) {
            assertEquals(100, in.readNBytes(100).length);
         }
      }
      assertEquals(List.of("big.bin"), names(home));
   }

   @Test
   void saysWhatIsMissingOrTaken() throws IOException {
      Path home = connect("amy").home();
      Files.writeString(server.folder().resolve("x.txt"), "1");
      assertThrows(NoSuchFileException.class, () -> Files.size(home.resolve("none/none.txt")));
      assertThrows(NoSuchFileException.class, () -> connect("amy").source().list(home.resolve("none")));
      assertThrows(NoSuchFileException.class, () -> Files.delete(home.resolve("none.txt")));
      assertThrows(FileAlreadyExistsException.class, () -> write(home.resolve("x.txt")));
      String message = assertThrows(IOException.class, () -> write(home.resolve("a\r\nDELE x.txt"))).getMessage();
      assertEquals("FTP cannot have line breaks in names", message);
      assertEquals(List.of("x.txt"), names(home));
   }

   @Test
   void anUploadThatTheServerBreaksOffFails() throws IOException {
      Path home = connect("amy").home();
      OutputStream out = Files.newOutputStream(home.resolve("x.txt"), StandardOpenOption.CREATE_NEW);
      out.write(1);
      server.stop();
      assertThrows(IOException.class, out::close);
      server.start();
   }

   @Test
   void aLostConnectionIsMadeAgain() throws IOException {
      Connected connected = connect("amy");
      Files.writeString(server.folder().resolve("x.txt"), "1");
      server.stop();
      String message = assertThrows(IOException.class, () -> connected.source().list(connected.home())).getMessage();
      assertEquals("The connection to 127.0.0.1 was lost", message);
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
   void saysWhyThereIsNoConnection() {
      Server nobody = new Server(Protocol.FTP, "amy", "nobody.invalid", 21);
      assertEquals("There is no computer with this name",
            assertThrows(IOException.class, () -> servers.connect(nobody, new Answers())).getMessage());
   }

   private Connected connect(String user) throws IOException {
      return servers.connect(server.as(user), new Answers("secret"));
   }

   private static void write(Path file) throws IOException {
      Files.newOutputStream(file, StandardOpenOption.CREATE_NEW).close();
   }

   private static String read(Path file) throws IOException {
      try (InputStream in = Files.newInputStream(file)) {
         return new String(in.readAllBytes());
      }
   }

   private static List<String> names(Path folder) throws IOException {
      return new FtpFileSource((FtpFileSystem) folder.getFileSystem(), () -> "").list(folder).stream()
            .map(FileEntry::name)
            .toList();
   }
}
