package com.devlambda.mandorla.core.operation;

import com.devlambda.mandorla.core.command.CommandRegistry;
import com.devlambda.mandorla.core.command.DefaultCommands;
import com.devlambda.mandorla.core.fs.FakeArchives;
import com.devlambda.mandorla.core.fs.FileEntry;
import com.devlambda.mandorla.core.fs.FileOpener;
import com.devlambda.mandorla.core.fs.FileSources;
import com.devlambda.mandorla.core.fs.NioAttributeEditor;
import com.devlambda.mandorla.core.fs.NioFileSource;
import com.devlambda.mandorla.core.fs.UnixAttributes;
import com.devlambda.mandorla.core.operation.Decision.Choice;
import com.devlambda.mandorla.core.panel.PanelModel;
import com.devlambda.mandorla.core.panel.Side;
import com.devlambda.mandorla.core.panel.Workspace;
import com.google.common.jimfs.Configuration;
import com.google.common.jimfs.Jimfs;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.FileSystem;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/// Runs the real commands on two panels, `/a` (active) and `/b`. `other` is a second file system: moving there
/// takes the same route as moving to another drive.
class OperationTest {

   private static final Executor DIRECT = Runnable::run;

   private final FileSystem fs = Jimfs.newFileSystem(Configuration.unix());
   private final FileSystem other = Jimfs.newFileSystem(Configuration.unix());
   private final ScriptedPrompts prompts = new ScriptedPrompts();
   private final List<Path> trashed = new ArrayList<>();
   private final Set<String> tooBig = new HashSet<>();
   private final List<Job> jobs = new ArrayList<>();
   private final NioFileSource source = new NioFileSource(fs);
   private final Workspace workspace = new Workspace(new PanelModel(source, DIRECT, DIRECT),
         new PanelModel(source, DIRECT, DIRECT));
   private final OperationService service = new OperationService(DIRECT, DIRECT, new ListTrash(),
         new NioAttributeEditor(), prompts);
   private final CommandRegistry registry = registry();

   OperationTest() throws IOException {
      Files.createDirectories(fs.getPath("/a"));
      Files.createDirectories(fs.getPath("/b"));
      Files.createDirectories(other.getPath("/b"));
      OperationCommands.install(registry, service, prompts, workspace);
      service.onFinished(jobs::add);
   }

   @Test
   void copyTakesAWholeTreeWithItsTimestamps() throws IOException {
      write(fs, "/a/dir/sub/one.txt", "1");
      FileTime time = FileTime.fromMillis(1_000_000);
      Files.setLastModifiedTime(fs.getPath("/a/dir/sub/one.txt"), time);
      run(DefaultCommands.COPY, "/a", "/b");
      assertEquals("1", read(fs, "/b/dir/sub/one.txt"));
      assertEquals(time, Files.getLastModifiedTime(fs.getPath("/b/dir/sub/one.txt")));
      assertEquals("1", read(fs, "/a/dir/sub/one.txt"));
      assertEquals(List.of("dir"), names(Side.RIGHT));
   }

   @Test
   void moveWithinAVolume() throws IOException {
      write(fs, "/a/dir/one.txt", "1");
      run(DefaultCommands.MOVE, "/a", "/b");
      assertEquals("1", read(fs, "/b/dir/one.txt"));
      assertFalse(Files.exists(fs.getPath("/a/dir")));
      assertEquals(List.of(), names(Side.LEFT));
   }

   @Test
   void moveToAnotherVolumeCopiesThenRemoves() throws IOException {
      write(fs, "/a/dir/one.txt", "1");
      service.start(Job.move(Side.LEFT, List.of(fs.getPath("/a/dir")), other.getPath("/b")));
      assertTrue(jobs.getFirst().succeeded(), jobs.getFirst().failures().toString());
      assertEquals("1", read(other, "/b/dir/one.txt"));
      assertFalse(Files.exists(fs.getPath("/a/dir")));
      assertEquals(1, jobs.getFirst().progress());
   }

   @Test
   void nothingIsReplacedWithoutAnAnswer() throws IOException {
      write(fs, "/a/x.txt", "new");
      write(fs, "/b/x.txt", "old");
      prompts.answers.add(new Decision(Choice.SKIP, false));
      run(DefaultCommands.COPY, "/a", "/b");
      assertEquals("old", read(fs, "/b/x.txt"));
      prompts.answers.add(new Decision(Choice.KEEP_BOTH, false));
      run(DefaultCommands.COPY, "/a", "/b");
      assertEquals("old", read(fs, "/b/x.txt"));
      assertEquals("new", read(fs, "/b/x (2).txt"));
      prompts.answers.add(new Decision(Choice.REPLACE, false));
      run(DefaultCommands.COPY, "/a", "/b");
      assertEquals("new", read(fs, "/b/x.txt"));
   }

   @Test
   void aSkippedFileStaysBehindWhenItsFolderMoves() throws IOException {
      write(fs, "/a/dir/clash.txt", "new");
      write(fs, "/a/dir/free.txt", "free");
      write(other, "/b/dir/clash.txt", "old");
      prompts.answers.add(new Decision(Choice.SKIP, false));
      service.start(Job.move(Side.LEFT, List.of(fs.getPath("/a/dir")), other.getPath("/b")));
      assertEquals("new", read(fs, "/a/dir/clash.txt"));
      assertFalse(Files.exists(fs.getPath("/a/dir/free.txt")));
      assertEquals("old", read(other, "/b/dir/clash.txt"));
      assertEquals("free", read(other, "/b/dir/free.txt"));
   }

   @Test
   void oneAnswerCanCoverAllConflicts() throws IOException {
      for (String name : List.of("1", "2", "3")) {
         write(fs, "/a/" + name, "new");
         write(fs, "/b/" + name, "old");
      }
      prompts.answers.add(new Decision(Choice.REPLACE, true));
      open("/a", "/b");
      workspace.active().markAll();
      assertTrue(registry.find(DefaultCommands.COPY).orElseThrow().run(workspace));
      assertEquals("new", read(fs, "/b/3"));
      assertEquals(List.of(), workspace.active().markedEntries());
   }

   @Test
   void aFolderIsNeverReplacedByAFile() throws IOException {
      write(fs, "/a/x", "file");
      write(fs, "/b/x/precious.txt", "keep");
      prompts.answers.add(new Decision(Choice.KEEP_BOTH, false));
      run(DefaultCommands.COPY, "/a", "/b");
      assertFalse(prompts.conflicts.getFirst().replaceable());
      assertEquals("keep", read(fs, "/b/x/precious.txt"));
      assertEquals("file", read(fs, "/b/x (2)"));
   }

   @Test
   void cancellingAConflictStopsAndLeavesNoTemporaryFiles() throws IOException {
      write(fs, "/a/x.txt", "new");
      write(fs, "/b/x.txt", "old");
      prompts.answers.add(Decision.CANCEL);
      run(DefaultCommands.COPY, "/a", "/b");
      assertTrue(jobs.getFirst().cancelled());
      assertEquals("old", read(fs, "/b/x.txt"));
      assertEquals(List.of("x.txt"), list("/b"));
   }

   @Test
   void copyingIntoTheSameFolderDuplicates() throws IOException {
      write(fs, "/a/x.txt", "1");
      run(DefaultCommands.COPY, "/a", "/a");
      assertEquals(List.of("x (2).txt", "x.txt"), list("/a"));
   }

   @Test
   void movingIntoTheSameFolderChangesNothing() throws IOException {
      write(fs, "/a/x.txt", "1");
      run(DefaultCommands.MOVE, "/a", "/a");
      assertEquals(List.of("x.txt"), list("/a"));
      assertFalse(jobs.getFirst().succeeded());
   }

   @Test
   void aFolderCannotGoInsideItself() throws IOException {
      write(fs, "/a/dir/inner/x.txt", "1");
      for (String command : List.of(DefaultCommands.COPY, DefaultCommands.MOVE)) {
         run(command, "/a", "/a/dir/inner");
         assertFalse(jobs.getLast().succeeded());
         assertEquals(List.of("x.txt"), list("/a/dir/inner"));
      }
   }

   @Test
   void linksAreCopiedAsLinks() throws IOException {
      write(fs, "/outside/big.txt", "1");
      Files.createSymbolicLink(fs.getPath("/a/link"), fs.getPath("/outside"));
      run(DefaultCommands.COPY, "/a", "/b");
      assertTrue(Files.isSymbolicLink(fs.getPath("/b/link")));
      service.start(Job.move(Side.LEFT, List.of(fs.getPath("/a/link")), other.getPath("/b")));
      assertEquals("1", read(fs, "/outside/big.txt"));
   }

   @Test
   void aNameCannotLeadOutOfTheFolderOnAnotherSystem() throws IOException {
      FileSystem windows = Jimfs.newFileSystem(Configuration.windows());
      Path target = Files.createDirectories(windows.getPath("C:\\home\\in"));
      for (String name : List.of("..\\evil.txt", "in\\evil.txt", "C:evil.txt", "fine.txt")) {
         write(fs, "/a/" + name, "1");
      }
      open("/a", "/b");
      workspace.active().setShowHidden(true);
      workspace.active().markAll();
      List<Path> sources = workspace.active().selection().stream()
            .map(FileEntry::path)
            .toList();
      service.start(Job.copy(Side.LEFT, sources, target));
      assertEquals(3, jobs.getFirst().failures().size());
      try (Stream<Path> all = Files.walk(windows.getPath("C:\\home"))) {
         assertEquals(List.of("fine.txt"),
               all
                     .filter(Files::isRegularFile)
                     .map(p -> p.getFileName().toString())
                     .toList());
      }
   }

   @Test
   void linksKeepTheirGoalOnAnotherFileSystem() throws IOException {
      Files.createSymbolicLink(fs.getPath("/a/link"), fs.getPath("../gone/x"));
      service.start(Job.copy(Side.LEFT, List.of(fs.getPath("/a/link")), other.getPath("/b")));
      assertEquals("../gone/x", Files.readSymbolicLink(other.getPath("/b/link")).toString());
      assertEquals(List.of(), jobs.getFirst().failures());
   }

   @Test
   void renameRefusesAnExistingName() throws IOException {
      write(fs, "/a/one", "1");
      write(fs, "/a/two", "2");
      prompts.name = "two";
      run(DefaultCommands.RENAME, "/a", "/b");
      assertEquals("This name already exists", jobs.getFirst().failures().getFirst().reason());
      assertEquals("2", read(fs, "/a/two"));
      prompts.name = "three";
      run(DefaultCommands.RENAME, "/a", "/b");
      assertEquals(List.of("three", "two"), list("/a"));
      assertEquals("three", workspace.active().cursorEntry().orElseThrow().name());
   }

   @Test
   void aNewFolderGetsTheCursor() throws IOException {
      write(fs, "/a/aaa/x", "1");
      prompts.name = "fresh";
      run(DefaultCommands.NEW_FOLDER, "/a", "/b");
      assertEquals("fresh", workspace.active().cursorEntry().orElseThrow().name());
   }

   @Test
   void permanentDeletionNeedsItsOwnConfirmationAndSparesLinkTargets() throws IOException {
      write(fs, "/a/dir/sub/one.txt", "1");
      write(fs, "/b/kept/two.txt", "2");
      Files.createSymbolicLink(fs.getPath("/a/dir/link"), fs.getPath("/b/kept"));
      tooBig.add("dir");
      prompts.confirm = true;
      run(DefaultCommands.DELETE, "/a", "/b");
      assertTrue(Files.exists(fs.getPath("/a/dir/sub/one.txt")));
      prompts.confirmPermanent = true;
      run(DefaultCommands.DELETE, "/a", "/b");
      assertEquals(List.of(), names(Side.LEFT));
      assertEquals("2", read(fs, "/b/kept/two.txt"));
      assertEquals(List.of(), trashed);
   }

   @Test
   void onlyWhatTheTrashRefusesIsDeletedPermanently() throws IOException {
      write(fs, "/a/big.bin", "1");
      write(fs, "/a/small.txt", "1");
      tooBig.add("big.bin");
      prompts.confirmPermanent = true;
      workspace.panel(Side.LEFT).navigate(fs.getPath("/a"));
      workspace.panel(Side.LEFT).markAll();
      registry.find(DefaultCommands.DELETE).orElseThrow().run(workspace);
      assertEquals(List.of(fs.getPath("/a/small.txt")), trashed);
      assertFalse(Files.exists(fs.getPath("/a/big.bin")));
   }

   @Test
   void deleteAsksFirstAndUsesTheTrash() throws IOException {
      write(fs, "/a/x.txt", "1");
      prompts.confirm = false;
      run(DefaultCommands.DELETE, "/a", "/b");
      assertEquals(List.of(), trashed);
      prompts.confirm = true;
      run(DefaultCommands.DELETE, "/a", "/b");
      assertEquals(List.of(fs.getPath("/a/x.txt")), trashed);
   }

   @Test
   void aPanelLeavesAFolderThatIsGone() throws IOException {
      write(fs, "/a/dir/sub/x.txt", "1");
      open("/a", "/a/dir/sub");
      prompts.confirm = true;
      service.start(Job.move(Side.LEFT, List.of(fs.getPath("/a/dir")), fs.getPath("/b")));
      assertEquals(fs.getPath("/a"), workspace.inactive().location());
   }

   @Test
   void whatIsInAnArchiveIsCopiedOutButNeverChanged() throws IOException {
      FileSources sources = new FileSources(source);
      write(fs, "/b/photos.zip", "zip");
      FakeArchives archives = new FakeArchives(sources, fs.getPath("/b/photos.zip"));
      Files.writeString(archives.inside.getPath("/kyoto.jpg"), "jpg");
      PanelModel archive = new PanelModel(sources, archives, DIRECT, DIRECT, Clock.systemDefaultZone());
      PanelModel folder = new PanelModel(sources, archives, DIRECT, DIRECT, Clock.systemDefaultZone());
      Workspace inArchive = new Workspace(archive, folder);
      CommandRegistry commands = registry();
      OperationCommands.install(commands, service, prompts, inArchive);
      archive.navigate(archives.root());
      folder.navigate(fs.getPath("/b"));
      archive.setCursor(archives.inside.getPath("/kyoto.jpg"));
      List<String> enabled = Stream.of(DefaultCommands.COPY, DefaultCommands.MOVE, DefaultCommands.RENAME,
            DefaultCommands.DELETE, DefaultCommands.NEW_FOLDER)
            .filter(id -> commands.find(id).orElseThrow().isEnabled(inArchive))
            .toList();
      assertEquals(List.of(DefaultCommands.COPY), enabled);
      inArchive.switchActive();
      folder.setCursor(fs.getPath("/b/photos.zip"));
      assertTrue(commands.find(DefaultCommands.DELETE).orElseThrow().isEnabled(inArchive));
      assertFalse(commands.find(DefaultCommands.COPY).orElseThrow().isEnabled(inArchive));
   }

   @Test
   void namesWithPathsOrDotsAreRefused() {
      Path dir = fs.getPath("/a");
      for (String bad : List.of("", " ", ".", "..", "x/y", "/x", "x.")) {
         assertTrue(Names.problem(dir, bad).isPresent(), bad);
      }
      assertEquals(Optional.empty(), Names.problem(dir, "fine name.txt"));
   }

   private CommandRegistry registry() {
      FileOpener ignore = f -> { };
      return DefaultCommands.create(ignore);
   }

   private void open(String left, String right) {
      workspace.panel(Side.LEFT).navigate(fs.getPath(left));
      workspace.panel(Side.RIGHT).navigate(fs.getPath(right));
      workspace.panel(Side.LEFT).setCursor(0);
   }

   private void run(String command, String left, String right) {
      open(left, right);
      assertTrue(registry.find(command).orElseThrow().run(workspace), command + " is disabled");
   }

   private List<String> names(Side side) {
      return workspace.panel(side).entries().stream()
            .map(FileEntry::name)
            .toList();
   }

   private List<String> list(String directory) throws IOException {
      try (Stream<Path> paths = Files.list(fs.getPath(directory))) {
         return paths
               .map(p -> p.getFileName().toString())
               .sorted()
               .toList();
      }
   }

   private static void write(FileSystem fs, String path, String text) throws IOException {
      Files.createDirectories(fs.getPath(path).getParent());
      Files.writeString(fs.getPath(path), text);
   }

   private static String read(FileSystem fs, String path) throws IOException {
      return Files.readString(fs.getPath(path));
   }

   private final class ListTrash implements Trash {

      @Override
      public void moveToTrash(Path path) {
         trashed.add(path);
      }

      @Override
      public Optional<String> objection(Path path) {
         return tooBig.contains(path.getFileName().toString()) ? Optional.of("Too big") : Optional.empty();
      }
   }

   private static final class ScriptedPrompts implements Prompts {

      private final List<Decision> answers = new ArrayList<>();
      private final List<Conflict> conflicts = new ArrayList<>();
      private String name;
      private boolean confirm;
      private boolean confirmPermanent;

      @Override
      public void permissions(Side side, String title, List<UnixAttributes> current,
            Consumer<AttributeChange> accepted) {
         throw new AssertionError(title);
      }

      @Override
      public void modified(Side side, String title, Instant current, Consumer<Instant> accepted) {
         throw new AssertionError(title);
      }

      @Override
      public void success(Side side, String title, String detail) {
         throw new AssertionError(title);
      }

      @Override
      public void notice(Side side, String title, String detail) {
         throw new AssertionError(title);
      }

      @Override
      public void confirmPermanent(Side side, String question, String detail, String action, Runnable accepted) {
         if (confirmPermanent) accepted.run();
      }

      @Override
      public void name(Side side, String title, String initial, Function<String, Optional<String>> problem,
            Consumer<String> accepted) {
         accepted.accept(name);
      }

      @Override
      public void confirm(Side side, String question, String detail, String action, Runnable accepted) {
         if (confirm) accepted.run();
      }

      @Override
      public void conflict(Side side, Conflict conflict, CompletableFuture<Decision> answer) {
         conflicts.add(conflict);
         answer.complete(answers.removeFirst());
      }
   }
}
