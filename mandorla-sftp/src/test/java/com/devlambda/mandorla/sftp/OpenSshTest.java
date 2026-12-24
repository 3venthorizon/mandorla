package com.devlambda.mandorla.sftp;

import com.devlambda.mandorla.core.fs.FileEntry;
import com.devlambda.mandorla.core.fs.FileSource.Space;
import com.devlambda.mandorla.core.fs.NioAttributeEditor;
import com.devlambda.mandorla.core.fs.UnixAttributes;
import com.devlambda.mandorla.core.operation.Decision.Choice;
import com.devlambda.mandorla.core.operation.Job;
import com.devlambda.mandorla.core.operation.PropertyChange;
import com.devlambda.mandorla.core.panel.Side;
import com.devlambda.mandorla.core.properties.FileProperties;
import com.devlambda.mandorla.core.properties.FolderTotals;
import com.devlambda.mandorla.core.properties.FolderTotals.Totals;
import com.devlambda.mandorla.core.properties.NioPropertyReader;
import com.devlambda.mandorla.core.server.Server;
import com.devlambda.mandorla.core.server.Servers.Connected;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.AccessDeniedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/// What only a real server shows. How to start one is in `src/test/openssh/Containerfile`.
@EnabledIfEnvironmentVariable(named = "MANDORLA_OPENSSH", matches = ".+")
class OpenSshTest {

   private static final String ODD = "odd $(touch pwned) `x` 'q' \"d\" \\ ;&.txt";

   @TempDir
   private Path temporary;
   private SftpServers servers;
   private final NioAttributeEditor editor = new NioAttributeEditor();
   private final Jobs jobs = new Jobs(Choice.REPLACE);
   private Connected amy;
   private Connected root;
   private Path work;

   @BeforeEach
   void start() throws IOException {
      servers = new SftpServers(temporary.resolve("ssh"));
      amy = connect("amy");
      root = connect("root");
      work = amy.home().resolve("work");
      Files.createDirectory(work);
   }

   @AfterEach
   void stop() throws IOException {
      assertEquals(List.of(), jobs.run(Job.delete(Side.LEFT, List.of(asRoot(work)))));
      servers.close();
   }

   @Test
   void listsModesOwnersAndLinks() throws IOException {
      Files.createDirectory(work.resolve("shared"));
      editor.setGroup(work.resolve("shared"), "www-data");
      editor.setMode(work.resolve("shared"), 02775);
      Files.createSymbolicLink(work.resolve("link"), amy.home().getFileSystem().getPath("shared"));
      Files.createSymbolicLink(work.resolve("dead"), amy.home().getFileSystem().getPath("gone"));
      var entries = list(amy, work);
      assertEquals(Optional.of(new UnixAttributes(02775, "amy", "www-data")), entries.get("shared").unix());
      assertTrue(entries.get("link").link() && entries.get("link").directory());
      assertTrue(entries.get("dead").link() && !entries.get("dead").directory());
      assertEquals("shared", Files.readSymbolicLink(work.resolve("link")).toString());
      assertEquals(work.resolve("shared"), work.resolve("link").toRealPath());
   }

   @Test
   void showsAndChangesProperties() throws IOException {
      Files.createDirectories(work.resolve("dir/sub"));
      write(work.resolve("dir/sub/a.txt"), "12345");
      Path file = write(work.resolve("x.txt"), "abc");
      FileProperties p = new NioPropertyReader().read(list(amy, work).get("x.txt"));
      assertEquals(3, p.size());
      assertEquals(Optional.of("amy"), p.owner());
      assertTrue(p.flags().isEmpty());
      assertTrue(p.details().isEmpty());
      Consumer<Totals> ignore = t -> { };
      Totals totals = FolderTotals.count(List.of(work.resolve("dir")), () -> false, ignore);
      assertEquals(new Totals(1, 1, 5, 0, true), totals);

      Instant time = Instant.parse("2024-05-06T07:08:09Z");
      assertEquals(List.of(), jobs.run(Job.properties(Side.LEFT, List.of(file), new PropertyChange.Modified(time))));
      assertEquals(time, Files.getLastModifiedTime(file).toInstant());
   }

   @Test
   void knowsTheFreeSpace() {
      Space space = amy.source().space(work).orElseThrow();
      assertTrue(space.free() > 0 && space.free() < space.total(), space.toString());
   }

   @Test
   void changesTheOwnerOfOddlyNamedFiles() throws IOException {
      write(work.resolve(ODD), "1");
      Path file = asRoot(work.resolve(ODD));
      editor.setMode(file, 0644);
      editor.setOwner(file, "only");
      editor.setGroup(file, "www-data");
      assertEquals(new UnixAttributes(0644, "only", "www-data"), editor.read(file));
      editor.setOwner(file, "4321");
      assertEquals("4321", editor.read(file).owner());
      assertEquals(List.of(ODD),
            list(amy, work).keySet().stream()
                  .toList());
      assertFalse(list(amy, amy.home()).containsKey("pwned"));
      assertFalse(list(root, root.home()).containsKey("pwned"));
   }

   @Test
   void saysWhyTheOwnerStays() throws IOException {
      Path file = write(work.resolve("x.txt"), "1");
      assertEquals("Only an administrator can change the owner", failure(() -> editor.setOwner(file, "root")));
      assertEquals("There is no user nobody-here", failure(() -> editor.setOwner(file, "nobody-here")));
      assertEquals("There is no user a; id", failure(() -> editor.setOwner(file, "a; id")));
      assertEquals("There is no group nobodies", failure(() -> editor.setGroup(file, "nobodies")));
      Path other = write(root.home().resolve("theirs.txt"), "1");
      Path seen = asRoot(work).resolve("theirs.txt");
      assertEquals(List.of(), jobs.run(Job.move(Side.LEFT, List.of(other), seen.getParent())));
      assertEquals("Only its owner can change the permissions",
            failure(() -> editor.setMode(work.resolve("theirs.txt"), 0777)));
   }

   @Test
   void aServerForSftpOnlyDoesNotPretend() throws IOException {
      Connected only = connect("only");
      Path file = write(only.home().resolve("x.txt"), "1");
      assertEquals("The server did not change it. It may allow SFTP only", failure(() -> editor.setGroup(file, "amy")));
      Files.delete(file);
   }

   @Test
   void movesBetweenDisksOfTheServer() throws IOException {
      Files.createDirectory(work.resolve("dir"));
      write(work.resolve("dir/x.txt"), "1");
      Files.setLastModifiedTime(work.resolve("dir/x.txt"), FileTime.fromMillis(1_000_000_000_000L));
      Path other = amy.home().getFileSystem().getPath("/mnt/other");
      assertEquals(List.of(), jobs.run(Job.move(Side.LEFT, List.of(work.resolve("dir")), other)));
      assertEquals("1", read(other.resolve("dir/x.txt")));
      assertEquals(1_000_000_000_000L, Files.getLastModifiedTime(other.resolve("dir/x.txt")).toMillis());
      assertTrue(list(amy, work).isEmpty());
      assertEquals(List.of(), jobs.run(Job.delete(Side.LEFT, List.of(other.resolve("dir")))));
   }

   @Test
   void aFullDiskIsReportedAndLeavesNothing() throws IOException {
      Path big = Files.write(temporary.resolve("big.bin"), new byte[5_000_000]);
      Path full = amy.home().getFileSystem().getPath("/mnt/full");
      assertEquals(List.of("big.bin: The server could not store it. Its disk may be full"),
            jobs.run(Job.copy(Side.LEFT, List.of(big), full)));
      assertTrue(list(amy, full).isEmpty());
   }

   @Test
   void copiesLinksAndModesBetweenAccounts() throws IOException {
      write(work.resolve("run.sh"), "1");
      editor.setMode(work.resolve("run.sh"), 0750);
      Files.createSymbolicLink(work.resolve("link"), amy.home().getFileSystem().getPath("run.sh"));
      Path target = root.home().resolve("copy");
      Files.createDirectory(target);
      assertEquals(List.of(), jobs.run(Job.copy(Side.LEFT, List.of(work.resolve("run.sh"), work.resolve("link")),
            target)));
      assertEquals(new UnixAttributes(0750, "root", "root"), editor.read(target.resolve("run.sh")));
      assertEquals("run.sh", Files.readSymbolicLink(target.resolve("link")).toString());
      assertEquals(List.of(), jobs.run(Job.delete(Side.LEFT, List.of(target))));
   }

   @Test
   void refusesWhatIsNotAllowed() {
      Path secret = amy.home().getFileSystem().getPath("/root");
      assertThrows(AccessDeniedException.class, () -> amy.source().list(secret));
      assertEquals(List.of("shadow: Access denied, or in use by another program"),
            jobs.run(Job.copy(Side.LEFT, List.of(amy.home().getFileSystem().getPath("/etc/shadow")), temporary)));
      assertEquals(List.of("x: Access denied, or in use by another program"),
            jobs.run(Job.newFolder(Side.LEFT, amy.home().getFileSystem().getPath("/etc"), "x")));
   }

   @Test
   void aKeyFileIsAcceptedAndReadable() throws IOException {
      servers.setUpKey(amy.server(), Optional.of("open sesame"));
      Path folder = amy.home().resolve(".ssh");
      assertEquals(0700, editor.read(folder).mode());
      assertEquals(0600, editor.read(folder.resolve("authorized_keys")).mode());
      servers.disconnect(amy.server());
      assertFalse(servers.connect(amy.server(), new Answers()).byPassword());
      assertEquals(List.of(), jobs.run(Job.delete(Side.LEFT, List.of(folder))));
   }

   @Test
   void typingErrorsDoNotLockOut() throws IOException {
      servers.disconnect(amy.server());
      Answers answers = new Answers("a", "b", "c", "secret");
      assertTrue(servers.connect(amy.server(), answers).byPassword());
      servers.disconnect(amy.server());
      servers.connect(amy.server(), new Answers("secret"));
   }

   /// Prints the speed, as it depends on which of the two providers of ciphers is used.
   @Test
   void copiesLargeFiles() throws IOException {
      Path big = Files.write(temporary.resolve("big.bin"), new byte[200_000_000]);
      long start = System.nanoTime();
      assertEquals(List.of(), jobs.run(Job.copy(Side.LEFT, List.of(big), work)));
      long middle = System.nanoTime();
      assertEquals(List.of(), jobs.run(Job.copy(Side.LEFT, List.of(work.resolve("big.bin")),
            Files.createDirectory(temporary.resolve("back")))));
      System.out.printf("MB/s up %d, down %d%n", 200_000_000_000L / (middle - start),
            200_000_000_000L / (System.nanoTime() - middle));
      assertEquals(-1, Files.mismatch(big, temporary.resolve("back/big.bin")));
   }

   private Connected connect(String user) throws IOException {
      Server server = Server.parse(user + "@" + System.getenv("MANDORLA_OPENSSH")).orElseThrow();
      return servers.connect(server, new Answers("secret"));
   }

   private Path asRoot(Path path) {
      return root.home().getFileSystem().getPath(path.toString());
   }

   private static Map<String, FileEntry> list(Connected server, Path folder) throws IOException {
      return server.source().list(folder).stream()
            .collect(Collectors.toMap(FileEntry::name, Function.identity()));
   }

   private static Path write(Path file, String text) throws IOException {
      try (OutputStream out = Files.newOutputStream(file)) {
         out.write(text.getBytes(StandardCharsets.UTF_8));
      }
      return file;
   }

   private static String read(Path file) throws IOException {
      try (InputStream in = Files.newInputStream(file)) {
         return new String(in.readAllBytes(), StandardCharsets.UTF_8);
      }
   }

   private static String failure(Change change) {
      return assertThrows(IOException.class, change::run).getMessage();
   }

   @FunctionalInterface
   private interface Change {

      void run() throws IOException;
   }
}
