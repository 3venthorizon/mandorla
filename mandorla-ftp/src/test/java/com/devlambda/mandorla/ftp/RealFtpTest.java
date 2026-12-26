package com.devlambda.mandorla.ftp;

import com.devlambda.mandorla.core.fs.FileEntry;
import com.devlambda.mandorla.core.fs.NioAttributeEditor;
import com.devlambda.mandorla.core.operation.Decision.Choice;
import com.devlambda.mandorla.core.operation.Job;
import com.devlambda.mandorla.core.panel.Side;
import com.devlambda.mandorla.core.server.Protocol;
import com.devlambda.mandorla.core.server.Server;
import com.devlambda.mandorla.core.server.Servers.Connected;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.parallel.Execution;
import org.junit.jupiter.api.parallel.ExecutionMode;
import org.junit.jupiter.api.parallel.ResourceLock;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.nio.file.AccessDeniedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/// What only real servers show. How to start them, and which port is which, is in `src/test/servers`.
@Execution(ExecutionMode.CONCURRENT)
@EnabledIfEnvironmentVariable(named = "MANDORLA_FTP", matches = ".+")
class RealFtpTest {

   private static final int VSFTPD = 2121;
   private static final String LIMITED = "the servers that allow few connections";
   private static final int TWO_CONNECTIONS = 2122;
   private static final int ONE_CONNECTION = 2123;
   private static final int FROM_THE_START = 2124;
   private static final int PROFTPD = 2125;

   @TempDir
   private Path here;
   private FtpServers servers;
   private final Jobs jobs = new Jobs(Choice.REPLACE);
   /// The servers share the home folder.
   private final String name = "work-" + UUID.randomUUID();

   @BeforeEach
   void start() {
      servers = new FtpServers(here.resolve("known_certificates"));
   }

   @AfterEach
   void stop() throws IOException {
      Path work = connect(PROFTPD).home().resolve(name);
      if (Files.exists(work)) assertEquals(List.of(), jobs.run(Job.delete(Side.LEFT, List.of(work))));
      servers.close();
   }

   /// With enough files that a session that is not resumed, or only a few times, would show.
   @ParameterizedTest
   @ValueSource(ints = {VSFTPD, FROM_THE_START, PROFTPD})
   void copiesBothWays(int port) throws IOException {
      copiesBothWaysOver(port);
   }

   @ParameterizedTest
   @ResourceLock(LIMITED)
   @ValueSource(ints = {TWO_CONNECTIONS, ONE_CONNECTION})
   void copiesBothWaysOverFewConnections(int port) throws IOException {
      copiesBothWaysOver(port);
   }

   private void copiesBothWaysOver(int port) throws IOException {
      Path work = work(port);
      Path from = Files.createDirectories(here.resolve("dir/sub/empty")).getParent();
      Random random = new Random(port);
      FileTime time = FileTime.from(Instant.parse("2021-02-03T04:05:06Z"));
      for (int i = 0; i < 12; i++) {
         byte[] content = new byte[random.nextInt(2_000_000)];
         random.nextBytes(content);
         Files.write(from.resolve(i + " ünï [" + i + "] $(x).bin"), content);
      }
      Files.createFile(from.resolve("nothing"));
      Files.setLastModifiedTime(from.resolve("nothing"), time);
      assertEquals(List.of(), jobs.run(Job.copy(Side.LEFT, List.of(here.resolve("dir")), work)));
      assertEquals(time, Files.getLastModifiedTime(work.resolve("dir/sub/nothing")));

      Path back = Files.createDirectories(here.resolve("back"));
      assertEquals(List.of(), jobs.run(Job.move(Side.LEFT, List.of(work.resolve("dir")), back)));
      try (var files = Files.list(from)) {
         List<Path> sent = files
               .filter(Files::isRegularFile)
               .toList();
         for (Path file : sent) {
            assertEquals(-1, Files.mismatch(file, back.resolve("dir/sub").resolve(file.getFileName().toString())));
         }
      }
      assertTrue(Files.isDirectory(back.resolve("dir/sub/empty")));
      assertEquals(Map.of(), list(work));
   }

   @ParameterizedTest
   @ValueSource(ints = {VSFTPD, PROFTPD})
   void deletingAFolderLeavesAloneWhatALinkInItLeadsTo(int port) throws IOException {
      Path work = work(port);
      Files.createDirectories(work.resolve("kept"));
      Files.createDirectories(work.resolve("gone"));
      write(work.resolve("kept/x.txt"), "1");
      link(work + "/kept", work + "/gone/folder");
      link(work + "/kept/x.txt", work + "/gone/file");
      Path dead = write(work.resolve("dead"), "1");
      link(work + "/dead", work + "/gone/dead");
      Files.delete(dead);
      Map<String, FileEntry> entries = list(work.resolve("gone"));
      assertTrue(entries.get("folder").link() && entries.get("folder").directory());
      assertTrue(entries.get("file").link() && !entries.get("file").directory());
      assertTrue(entries.get("dead").link() && !entries.get("dead").directory());
      assertEquals(work + "/kept", Files.readSymbolicLink(work.resolve("gone/folder")).toString());
      assertEquals(1, Files.size(work.resolve("gone/file")));
      assertEquals(List.of("folder: FTP cannot create links"),
            jobs.run(Job.copy(Side.LEFT, List.of(work.resolve("gone/folder")), work.resolve("kept"))));
      assertEquals(List.of(), jobs.run(Job.delete(Side.LEFT, List.of(work.resolve("gone")))));
      assertEquals(Set.of("kept"), list(work).keySet());
      assertEquals(Set.of("x.txt"), list(work.resolve("kept")).keySet());
   }

   @ParameterizedTest
   @ValueSource(ints = {VSFTPD, PROFTPD})
   void showsAndChangesWhatBelongsToAFile(int port) throws IOException {
      Path work = work(port);
      Path file = write(work.resolve("x.txt"), "12345");
      FileEntry entry = list(work).get("x.txt");
      assertEquals(5, entry.size());
      assertTrue(Duration.between(entry.modified(), Instant.now()).abs().toMinutes() < 5, entry.toString());
      FileTime time = FileTime.from(Instant.parse("2024-05-06T07:08:09Z"));
      Files.setLastModifiedTime(file, time);
      assertEquals(time, Files.getLastModifiedTime(file));
      NioAttributeEditor editor = new NioAttributeEditor();
      editor.setMode(file, 0640);
      assertEquals(0640, editor.read(file).mode());
      if (port == VSFTPD) {
         String message = assertThrows(IOException.class, () -> editor.setMode(file, 02750)).getMessage();
         assertEquals("The server only sets the permissions to read, write and run", message);
         return;
      }
      editor.setMode(file, 02750);
      assertEquals(02750, list(work).get("x.txt").unix().orElseThrow().mode());
      assertEquals("FTP cannot change the owner",
            assertThrows(IOException.class, () -> editor.setOwner(file, "root")).getMessage());
   }

   @ParameterizedTest
   @ValueSource(ints = {VSFTPD, PROFTPD})
   void renamesReplacesAndRefuses(int port) throws IOException {
      Path work = work(port);
      write(work.resolve("a.txt"), "new");
      Files.createDirectory(work.resolve("b"));
      write(work.resolve("b/a.txt"), "old!");
      assertEquals(List.of(), jobs.run(Job.move(Side.LEFT, List.of(work.resolve("a.txt")), work.resolve("b"))));
      assertEquals(3, list(work.resolve("b")).get("a.txt").size());
      Path root = work.getFileSystem().getPath("/root");
      assertThrows(IOException.class, () -> list(root));
      assertFalse(Files.exists(root.resolve("x")));
      assertThrows(IOException.class, () -> write(work.getFileSystem().getPath("/etc/x"), "1"));
   }

   @Test
   @ResourceLock(LIMITED)
   void aCopyWithinTheServerNeedsTwoConnections() throws IOException {
      write(work(ONE_CONNECTION).resolve("x.txt"), "1");
      servers.disconnect(server(ONE_CONNECTION));
      Path two = connect(TWO_CONNECTIONS).home().resolve(name);
      Files.createDirectory(two.resolve("b"));
      assertEquals(List.of(), jobs.run(Job.copy(Side.LEFT, List.of(two.resolve("x.txt")), two.resolve("b"))));
      Path one = connect(ONE_CONNECTION).home().resolve(name);
      Files.createDirectory(one.resolve("c"));
      assertEquals(List.of("x.txt: The server allows only 1 connection at a time, which is not enough for this"),
            jobs.run(Job.copy(Side.LEFT, List.of(one.resolve("x.txt")), one.resolve("c"))));
      assertEquals(Map.of(), list(one.resolve("c")));
   }

   /// `AccessDeniedException` is what the app offers a better text for.
   @Test
   void tellsWhatIsNotAllowed() throws IOException {
      Path etc = connect(PROFTPD).home().getFileSystem().getPath("/etc/passwd");
      assertThrows(AccessDeniedException.class, () -> Files.delete(etc));
   }

   /// FTP has no command for links, but ProFTPD has one of its own.
   private void link(String to, String link) throws IOException {
      Path path = connect(PROFTPD).home().resolve(link);
      boolean made = ((FtpFileSystem) path.getFileSystem()).connection().request(path,
            client -> client.sendSiteCommand("SYMLINK " + to + " " + link));
      assertTrue(made);
   }

   private Path work(int port) throws IOException {
      return Files.createDirectory(connect(port).home().resolve(name));
   }

   private Connected connect(int port) throws IOException {
      return servers.connect(server(port), new Answers("secret"));
   }

   private static Server server(int port) {
      Protocol protocol = port == FROM_THE_START ? Protocol.FTPS : Protocol.FTP;
      return new Server(protocol, "amy", System.getenv("MANDORLA_FTP"), port);
   }

   private static Path write(Path file, String text) throws IOException {
      try (var out = Files.newOutputStream(file)) {
         out.write(text.getBytes());
      }
      return file;
   }

   private static Map<String, FileEntry> list(Path folder) throws IOException {
      return new FtpFileSource((FtpFileSystem) folder.getFileSystem(), () -> "").list(folder).stream()
            .collect(Collectors.toMap(FileEntry::name, Function.identity()));
   }
}
