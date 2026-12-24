package com.devlambda.mandorla.core.operation;

import com.devlambda.mandorla.core.command.CommandRegistry;
import com.devlambda.mandorla.core.command.DefaultCommands;
import com.devlambda.mandorla.core.fs.FileOpener;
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
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/// Does something to `/a` and `/b`, undoes it, and looks at every file. `other` stands for another drive.
class UndoTest {

   private static final Executor DIRECT = Runnable::run;
   private static final FileTime OLD = FileTime.fromMillis(1_000_000);

   private final FileSystem fs = Jimfs.newFileSystem(Configuration.unix());
   private final FileSystem other = Jimfs.newFileSystem(Configuration.unix());
   private final Answers prompts = new Answers();
   private final List<Path> trashed = new ArrayList<>();
   private final List<Job> jobs = new ArrayList<>();
   private final NioFileSource source = new NioFileSource(fs);
   private final Workspace workspace = new Workspace(new PanelModel(source, DIRECT, DIRECT),
         new PanelModel(source, DIRECT, DIRECT));
   private final OperationService service = new OperationService(this::work, DIRECT, new MovingTrash(),
         new NioAttributeEditor(), prompts);
   private final FileOpener ignore = f -> { };
   private final CommandRegistry registry = DefaultCommands.create(ignore);
   private boolean trashWorks = true;
   private boolean stopNext;

   UndoTest() throws IOException {
      for (FileSystem system : List.of(fs, other)) {
         Files.createDirectories(system.getPath("/a"));
         Files.createDirectories(system.getPath("/b"));
      }
      OperationCommands.install(registry, service, prompts, workspace);
      service.onFinished(jobs::add);
      workspace.panel(Side.LEFT).navigate(fs.getPath("/a"));
      workspace.panel(Side.RIGHT).navigate(fs.getPath("/b"));
   }

   @Test
   void nothingToUndoAtFirst() {
      assertFalse(registry.find(DefaultCommands.UNDO).orElseThrow().isEnabled(workspace));
   }

   @Test
   void aRenameIsTakenBack() throws IOException {
      write(fs, "/a/one", "1");
      write(fs, "/a/zero", "0");
      service.start(Job.rename(Side.LEFT, fs.getPath("/a/one"), "zzz"));
      undo();
      assertEquals(Map.of("/a/one", "1", "/a/zero", "0"), files(fs));
      assertEquals("one", workspace.active().cursorEntry().orElseThrow().name());
      assertFalse(registry.find(DefaultCommands.UNDO).orElseThrow().isEnabled(workspace));
   }

   @Test
   void aChangeOfLetterCaseIsTakenBack() throws IOException {
      FileSystem windows = Jimfs.newFileSystem(Configuration.windows());
      Files.createDirectories(windows.getPath("C:\\a"));
      Files.writeString(windows.getPath("C:\\a\\name"), "1");
      service.start(Job.rename(Side.LEFT, windows.getPath("C:\\a\\name"), "NAME"));
      undo();
      try (Stream<Path> paths = Files.list(windows.getPath("C:\\a"))) {
         assertEquals(List.of("name"),
               paths
                     .map(p -> p.getFileName().toString())
                     .toList());
      }
   }

   @Test
   void anOldPlaceThatIsTakenIsLeftAlone() throws IOException {
      write(fs, "/a/one", "1");
      move(fs, "one");
      write(fs, "/a/one", "newer");
      undo(false);
      assertEquals(Map.of("/a/one", "newer", "/b/one", "1"), files(fs));
      assertEquals("This name already exists", reason());
   }

   @Test
   void aMoveWithinAVolumeIsTakenBackWithLaterChanges() throws IOException {
      write(fs, "/a/dir/one", "1");
      write(fs, "/a/two", "2");
      move(fs, "dir", "two");
      write(fs, "/b/dir/one", "edited");
      undo();
      assertEquals(Map.of("/a/dir/one", "edited", "/a/two", "2"), files(fs));
   }

   @Test
   void aMoveToAnotherVolumeIsTakenBackWithItsTimestamps() throws IOException {
      write(fs, "/a/dir/sub/one", "1");
      Files.createDirectories(fs.getPath("/a/dir/empty"));
      for (String path : List.of("/a/dir/sub/one", "/a/dir/sub", "/a/dir/empty", "/a/dir")) {
         Files.setLastModifiedTime(fs.getPath(path), OLD);
      }
      move(other, "dir");
      assertEquals(Map.of("/b/dir/sub/one", "1"), files(other));
      undo();
      assertEquals(Map.of("/a/dir/sub/one", "1"), files(fs));
      assertEquals(Map.of(), files(other));
      assertFalse(Files.exists(other.getPath("/b/dir")));
      for (String path : List.of("/a/dir/sub/one", "/a/dir/sub", "/a/dir/empty", "/a/dir")) {
         assertEquals(OLD, Files.getLastModifiedTime(fs.getPath(path)), path);
      }
   }

   @Test
   void mergedFoldersAreTakenApart() throws IOException {
      for (FileSystem target : List.of(fs, other)) {
         write(fs, "/a/dir/new", "new");
         write(fs, "/a/dir/sub/new", "new");
         write(fs, "/a/dir/clash", "mine");
         write(target, "/b/dir/clash", "theirs");
         write(target, "/b/dir/old", "old");
         prompts.answers.add(new Decision(Choice.KEEP_BOTH, false));
         move(target, "dir");
         assertTrue(Files.exists(target.getPath("/b/dir/clash (2)")));
         undo();
         assertEquals("mine", Files.readString(fs.getPath("/a/dir/clash")));
         assertEquals("new", Files.readString(fs.getPath("/a/dir/sub/new")));
         assertEquals("new", Files.readString(fs.getPath("/a/dir/new")));
         try (Stream<Path> left = Files.list(target.getPath("/b/dir"))) {
            assertEquals(List.of("clash", "old"),
                  left
                        .map(p -> p.getFileName().toString())
                        .sorted()
                        .toList());
         }
      }
   }

   @Test
   void aReplacedFileIsReportedAsLost() throws IOException {
      write(fs, "/a/x", "new");
      write(fs, "/b/x", "old");
      prompts.answers.add(new Decision(Choice.REPLACE, false));
      move(fs, "x");
      undo(false);
      assertEquals(Map.of("/a/x", "new"), files(fs));
      assertTrue(reason().contains("cannot be brought back"), reason());
   }

   @Test
   void aCopyThatReplacedAFileStays() throws IOException {
      write(fs, "/a/x", "new");
      write(fs, "/b/x", "old");
      prompts.answers.add(new Decision(Choice.REPLACE, false));
      copy("x");
      undo(false);
      assertEquals(Map.of("/a/x", "new", "/b/x", "new"), files(fs));
   }

   @Test
   void copiesGoToTheTrashAsAWhole() throws IOException {
      write(fs, "/a/dir/sub/one", "1");
      write(fs, "/a/dir/two", "2");
      write(fs, "/b/mine", "mine");
      copy("dir");
      undo();
      assertEquals(Map.of("/a/dir/sub/one", "1", "/a/dir/two", "2", "/b/mine", "mine"), files(fs));
      assertEquals(List.of(fs.getPath("/b/dir")), trashed);
   }

   @Test
   void undoingAMergingCopyKeepsWhatWasThere() throws IOException {
      write(fs, "/a/dir/new", "new");
      write(fs, "/b/dir/old", "old");
      copy("dir");
      undo();
      assertEquals(Map.of("/a/dir/new", "new", "/b/dir/old", "old"), files(fs));
   }

   @Test
   void copiesChangedOrJoinedByOthersAreKept() throws IOException {
      for (String name : List.of("same", "edited", "sub/same")) {
         write(fs, "/a/dir/" + name, name);
      }
      copy("dir");
      write(fs, "/b/dir/edited", "my work");
      write(fs, "/b/dir/added", "my file");
      undo(false);
      assertEquals(List.of("/b/dir/added", "/b/dir/edited"),
            files(fs).keySet().stream()
                  .filter(p -> p.startsWith("/b"))
                  .toList());
      assertEquals(2, jobs.getLast().failures().size());
   }

   @Test
   void theLastCopyIsNeverRemoved() throws IOException {
      write(fs, "/a/x", "1");
      copy("x");
      Files.delete(fs.getPath("/a/x"));
      undo(false);
      assertEquals(Map.of("/b/x", "1"), files(fs));
   }

   @Test
   void withoutATrashTheUserDecides() throws IOException {
      write(fs, "/a/x", "1");
      copy("x");
      trashWorks = false;
      undoCommand();
      assertEquals(Map.of("/a/x", "1", "/b/x", "1"), files(fs));
      prompts.permanent = true;
      undo();
      assertEquals(Map.of("/a/x", "1"), files(fs));
      assertEquals(List.of(), trashed);
   }

   @Test
   void aNewFolderGoesOnlyWhileEmpty() throws IOException {
      service.start(Job.newFolder(Side.LEFT, fs.getPath("/a"), "fresh"));
      undo();
      assertFalse(Files.exists(fs.getPath("/a/fresh")));
      service.start(Job.newFolder(Side.LEFT, fs.getPath("/a"), "fresh"));
      write(fs, "/a/fresh/x", "1");
      undo(false);
      assertEquals(Map.of("/a/fresh/x", "1"), files(fs));
   }

   @Test
   void aDeletionIsExplainedBeforeOlderStepsAreUndone() throws IOException {
      write(fs, "/a/one", "1");
      write(fs, "/a/gone", "1");
      move(fs, "one");
      service.start(Job.trash(Side.LEFT, List.of(fs.getPath("/a/gone"))));
      undoCommand();
      assertEquals(List.of("Restore from the Recycle Bin"), prompts.told);
      assertEquals(Map.of("/b/one", "1"), files(fs));
      undo();
      assertEquals(Map.of("/a/one", "1"), files(fs));
   }

   @Test
   void operationsAreUndoneFromLastToFirst() throws IOException {
      write(fs, "/a/one", "1");
      move(fs, "one");
      service.start(Job.rename(Side.RIGHT, fs.getPath("/b/one"), "two"));
      undo();
      assertEquals(Map.of("/b/one", "1"), files(fs));
      undo();
      assertEquals(Map.of("/a/one", "1"), files(fs));
   }

   @Test
   void whatACancelledMoveDidCanBeUndone() throws IOException {
      for (String name : List.of("1", "2", "3")) {
         write(fs, "/a/" + name, name);
      }
      write(other, "/b/2", "old");
      prompts.answers.add(Decision.CANCEL);
      move(other, "1", "2", "3");
      assertTrue(jobs.getLast().cancelled());
      undo();
      assertEquals(Map.of("/a/1", "1", "/a/2", "2", "/a/3", "3"), files(fs));
      assertEquals(Map.of("/b/2", "old"), files(other));
   }

   @Test
   void aStoppedUndoCanBeContinued() throws IOException {
      write(fs, "/a/one", "1");
      move(fs, "one");
      stopNext = true;
      undo(false);
      assertEquals(Map.of("/b/one", "1"), files(fs));
      undo();
      assertEquals(Map.of("/a/one", "1"), files(fs));
   }

   @Test
   void aResultOutOfSightIsAnnounced() throws IOException {
      write(fs, "/a/one", "1");
      move(fs, "one");
      workspace.panel(Side.LEFT).navigate(fs.getPath("/"));
      undo();
      assertEquals(List.of("Undone"), prompts.told);
   }

   private void work(Runnable task) {
      if (stopNext) {
         stopNext = false;
         service.cancelRunning();
      }
      task.run();
   }

   private void copy(String... names) {
      service.start(Job.copy(Side.LEFT, sources(names), fs.getPath("/b")));
   }

   private void move(FileSystem target, String... names) {
      service.start(Job.move(Side.LEFT, sources(names), target.getPath("/b")));
   }

   private List<Path> sources(String... names) {
      return Stream.of(names)
            .map(n -> fs.getPath("/a", n))
            .toList();
   }

   private void undo() {
      undo(true);
   }

   private void undo(boolean success) {
      undoCommand();
      Job job = jobs.getLast();
      assertEquals(Job.Kind.UNDO, job.kind());
      assertEquals(success, job.succeeded(), job.failures().toString());
   }

   private void undoCommand() {
      assertTrue(registry.find(DefaultCommands.UNDO).orElseThrow().run(workspace), "Undo is disabled");
   }

   private String reason() {
      return jobs.getLast().failures().getFirst().reason();
   }

   /// Every file in `/a` and `/b` with its contents.
   private static Map<String, String> files(FileSystem fs) throws IOException {
      Map<String, String> files = new TreeMap<>();
      for (String root : List.of("/a", "/b")) {
         try (Stream<Path> paths = Files.walk(fs.getPath(root))) {
            List<Path> found = paths
                  .filter(Files::isRegularFile)
                  .toList();
            for (Path path : found) {
               files.put(path.toString(), Files.readString(path));
            }
         }
      }
      return files;
   }

   private static void write(FileSystem fs, String path, String text) throws IOException {
      Files.createDirectories(fs.getPath(path).getParent());
      Files.writeString(fs.getPath(path), text);
   }

   private final class MovingTrash implements Trash {

      @Override
      public void moveToTrash(Path path) throws IOException {
         if (!trashWorks) throw new IOException("No trash");
         Path bin = Files.createDirectories(path.getFileSystem().getPath("/bin"));
         Files.move(path, bin.resolve(path.getFileName()));
         trashed.add(path);
      }

      @Override
      public Optional<String> objection(Path path) {
         return trashWorks ? Optional.empty() : Optional.of("No trash");
      }
   }

   private static final class Answers implements Prompts {

      private final List<Decision> answers = new ArrayList<>();
      private final List<String> told = new ArrayList<>();
      private boolean permanent;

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
      public void name(Side side, String title, String initial, Function<String, Optional<String>> problem,
            Consumer<String> accepted) {
         throw new AssertionError(title);
      }

      @Override
      public void confirm(Side side, String question, String detail, String action, Runnable accepted) {
         throw new AssertionError(question);
      }

      @Override
      public void confirmPermanent(Side side, String question, String detail, String action, Runnable accepted) {
         if (permanent) accepted.run();
      }

      @Override
      public void notice(Side side, String title, String detail) {
         told.add(title);
      }

      @Override
      public void success(Side side, String title, String detail) {
         told.add(title);
      }

      @Override
      public void conflict(Side side, Conflict conflict, CompletableFuture<Decision> answer) {
         answer.complete(answers.removeFirst());
      }
   }
}
