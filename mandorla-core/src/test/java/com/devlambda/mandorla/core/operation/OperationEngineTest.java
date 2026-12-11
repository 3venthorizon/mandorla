package com.devlambda.mandorla.core.operation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.FileSystem;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.stream.Stream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devlambda.mandorla.core.operation.OperationResult.Status;
import com.google.common.jimfs.Configuration;
import com.google.common.jimfs.Jimfs;

class OperationEngineTest {

   private static final ProgressListener IGNORE = progress -> { };
   private static final Instant OLD = Instant.parse("2020-01-01T00:00:00Z");
   private static final Instant NEW = Instant.parse("2025-01-01T00:00:00Z");

   private final OperationEngine engine = new OperationEngine(Runnable::run);

   private FileSystem fileSystem;
   private Path src;
   private Path dst;

   @BeforeEach
   void setUp() throws IOException {
      fileSystem = Jimfs.newFileSystem(Configuration.unix());
      src = Files.createDirectories(fileSystem.getPath("/src"));
      dst = Files.createDirectories(fileSystem.getPath("/dst"));
   }

   @AfterEach
   void tearDown() throws IOException {
      fileSystem.close();
   }

   @Test
   void copiesAFileWithItsContentAndTimestamp() throws IOException {
      Path file = write(src.resolve("a.txt"), "hello", OLD);

      OperationResult result = run(new Operation.Copy(List.of(file), dst), automatic(ConflictAction.ABORT));

      assertEquals(Status.COMPLETED, result.status());
      assertEquals("hello", Files.readString(dst.resolve("a.txt")));
      assertEquals(OLD, Files.getLastModifiedTime(dst.resolve("a.txt")).toInstant());
      assertTrue(Files.exists(file));
   }

   @Test
   void copiesAFolderTreeIncludingEmptyFolders() throws IOException {
      Files.createDirectories(src.resolve("tree/empty"));
      write(src.resolve("tree/one.txt"), "1", OLD);
      write(src.resolve("tree/sub/two.txt"), "22", OLD);

      OperationResult result = run(new Operation.Copy(List.of(src.resolve("tree")), dst),
            automatic(ConflictAction.ABORT));

      assertEquals(Status.COMPLETED, result.status());
      assertTrue(Files.isDirectory(dst.resolve("tree/empty")));
      assertEquals("1", Files.readString(dst.resolve("tree/one.txt")));
      assertEquals("22", Files.readString(dst.resolve("tree/sub/two.txt")));
      assertTrue(Files.exists(src.resolve("tree/one.txt")));
   }

   @Test
   void copiesALinkAsALink() throws IOException {
      Path file = write(src.resolve("real.txt"), "x", OLD);
      Files.createSymbolicLink(src.resolve("link"), file);

      run(new Operation.Copy(List.of(src.resolve("link")), dst), automatic(ConflictAction.ABORT));

      assertTrue(Files.isSymbolicLink(dst.resolve("link")));
      assertEquals(file, Files.readSymbolicLink(dst.resolve("link")));
   }

   @Test
   void rejectsCopyingAFolderIntoItself() throws IOException {
      Files.createDirectories(src.resolve("tree/inner"));

      OperationResult result = run(new Operation.Copy(List.of(src.resolve("tree")), src.resolve("tree/inner")),
            automatic(ConflictAction.ABORT));

      assertEquals(Status.FAILED, result.status());
      assertTrue(result.failures().get(0).message().contains("into itself"));
   }

   @Test
   void rejectsCopyingOntoTheSamePath() throws IOException {
      Path file = write(src.resolve("a.txt"), "x", OLD);

      OperationResult result = run(new Operation.Copy(List.of(file), src), automatic(ConflictAction.OVERWRITE));

      assertEquals(Status.FAILED, result.status());
      assertEquals("x", Files.readString(file));
   }

   @Test
   void rejectsATargetThatIsNotAFolder() throws IOException {
      Path file = write(src.resolve("a.txt"), "x", OLD);

      OperationResult result = run(new Operation.Copy(List.of(file), dst.resolve("missing")),
            automatic(ConflictAction.OVERWRITE));

      assertEquals(Status.FAILED, result.status());
   }

   @Test
   void conflictSkipKeepsTheExistingTarget() throws IOException {
      Path file = write(src.resolve("a.txt"), "new", NEW);
      write(dst.resolve("a.txt"), "old", OLD);

      OperationResult result = run(new Operation.Copy(List.of(file), dst), automatic(ConflictAction.SKIP));

      assertEquals("old", Files.readString(dst.resolve("a.txt")));
      assertEquals(1, result.stepsSkipped());
      assertEquals(Status.COMPLETED, result.status());
   }

   @Test
   void conflictOverwriteReplacesTheTarget() throws IOException {
      Path file = write(src.resolve("a.txt"), "new", NEW);
      write(dst.resolve("a.txt"), "old", OLD);

      run(new Operation.Copy(List.of(file), dst), automatic(ConflictAction.OVERWRITE));

      assertEquals("new", Files.readString(dst.resolve("a.txt")));
      assertFalse(Files.exists(dst.resolve("a.txt.mandorla-part")));
   }

   @Test
   void conflictKeepBothUsesTheNextFreeNumberedName() throws IOException {
      Path file = write(src.resolve("a.txt"), "new", NEW);
      write(dst.resolve("a.txt"), "old", OLD);

      run(new Operation.Copy(List.of(file), dst), automatic(ConflictAction.KEEP_BOTH));
      run(new Operation.Copy(List.of(file), dst), automatic(ConflictAction.KEEP_BOTH));

      assertEquals("old", Files.readString(dst.resolve("a.txt")));
      assertEquals("new", Files.readString(dst.resolve("a (2).txt")));
      assertEquals("new", Files.readString(dst.resolve("a (3).txt")));
   }

   @Test
   void overwriteIfNewerOnlyReplacesOlderTargets() throws IOException {
      Path newer = write(src.resolve("newer.txt"), "from-src", NEW);
      Path older = write(src.resolve("older.txt"), "from-src", OLD);
      write(dst.resolve("newer.txt"), "in-dst", OLD);
      write(dst.resolve("older.txt"), "in-dst", NEW);

      run(new Operation.Copy(List.of(newer, older), dst), automatic(ConflictAction.OVERWRITE_IF_NEWER));

      assertEquals("from-src", Files.readString(dst.resolve("newer.txt")));
      assertEquals("in-dst", Files.readString(dst.resolve("older.txt")));
   }

   @Test
   void applyToAllAsksOnlyOnce() throws IOException {
      List<Path> files = new ArrayList<>();

      for (String name : List.of("a", "b", "c")) {
         files.add(write(src.resolve(name), "new", NEW));
         write(dst.resolve(name), "old", OLD);
      }

      RecordingInteraction interaction = new RecordingInteraction(new Resolution(ConflictAction.SKIP, true));

      run(new Operation.Copy(files, dst), interaction);

      assertEquals(1, interaction.conflicts.size());
      assertEquals("old", Files.readString(dst.resolve("c")));
   }

   @Test
   void abortingOnAConflictStopsTheOperation() throws IOException {
      Path first = write(src.resolve("a"), "new", NEW);
      Path second = write(src.resolve("b"), "new", NEW);
      write(dst.resolve("a"), "old", OLD);

      OperationResult result = run(new Operation.Copy(List.of(first, second), dst), automatic(ConflictAction.ABORT));

      assertEquals(Status.CANCELLED, result.status());
      assertFalse(Files.exists(dst.resolve("b")));
   }

   @Test
   void errorsCanBeRetriedAndThenSkipped() throws IOException {
      Path file = write(src.resolve("a.txt"), "new", NEW);
      Files.createDirectories(dst.resolve("a.txt/inner"));
      RecordingInteraction interaction = new RecordingInteraction(Resolution.of(ConflictAction.OVERWRITE),
            ErrorAction.RETRY, ErrorAction.SKIP);

      OperationResult result = run(new Operation.Copy(List.of(file), dst), interaction);

      assertEquals(2, interaction.errors.size());
      assertEquals(Status.COMPLETED, result.status());
      assertEquals(1, result.failures().size());
      assertEquals(file, result.failures().get(0).path());
      assertTrue(Files.isDirectory(dst.resolve("a.txt")));
      assertFalse(Files.exists(dst.resolve("a.txt.mandorla-part")));
   }

   @Test
   void errorAbortEndsTheOperation() throws IOException {
      Path file = write(src.resolve("a.txt"), "new", NEW);
      Files.createDirectories(dst.resolve("a.txt/inner"));

      OperationResult result = run(new Operation.Copy(List.of(file), dst),
            new RecordingInteraction(Resolution.of(ConflictAction.OVERWRITE), ErrorAction.ABORT));

      assertEquals(Status.CANCELLED, result.status());
   }

   @Test
   void movesAFileAndAFolderWithinTheVolume() throws IOException {
      Path file = write(src.resolve("a.txt"), "hello", OLD);
      write(src.resolve("tree/b.txt"), "b", OLD);

      OperationResult result = run(new Operation.Move(List.of(file, src.resolve("tree")), dst),
            automatic(ConflictAction.ABORT));

      assertEquals(Status.COMPLETED, result.status());
      assertEquals("hello", Files.readString(dst.resolve("a.txt")));
      assertEquals("b", Files.readString(dst.resolve("tree/b.txt")));
      assertFalse(Files.exists(file));
      assertFalse(Files.exists(src.resolve("tree")));
   }

   @Test
   void moveMergesIntoAnExistingFolderAndKeepsWhatWasSkipped() throws IOException {
      write(src.resolve("dir/x.txt"), "src-x", NEW);
      write(src.resolve("dir/y.txt"), "src-y", NEW);
      write(dst.resolve("dir/x.txt"), "dst-x", OLD);

      run(new Operation.Move(List.of(src.resolve("dir")), dst), automatic(ConflictAction.SKIP));

      assertEquals("dst-x", Files.readString(dst.resolve("dir/x.txt")));
      assertEquals("src-y", Files.readString(dst.resolve("dir/y.txt")));
      assertEquals("src-x", Files.readString(src.resolve("dir/x.txt")));
      assertFalse(Files.exists(src.resolve("dir/y.txt")));
   }

   @Test
   void moveMergeWithOverwriteEmptiesTheSource() throws IOException {
      write(src.resolve("dir/x.txt"), "src-x", NEW);
      write(dst.resolve("dir/x.txt"), "dst-x", OLD);

      run(new Operation.Move(List.of(src.resolve("dir")), dst), automatic(ConflictAction.OVERWRITE));

      assertEquals("src-x", Files.readString(dst.resolve("dir/x.txt")));
      assertFalse(Files.exists(src.resolve("dir")));
   }

   @Test
   void moveToAnotherFileSystemCopiesThenDeletes() throws IOException {
      try (FileSystem other = Jimfs.newFileSystem(Configuration.unix())) {
         Path otherTarget = Files.createDirectories(other.getPath("/target"));
         write(src.resolve("tree/a.txt"), "payload", OLD);

         OperationResult result = run(new Operation.Move(List.of(src.resolve("tree")), otherTarget),
               automatic(ConflictAction.ABORT));

         assertEquals(Status.COMPLETED, result.status());
         assertEquals("payload", Files.readString(otherTarget.resolve("tree/a.txt")));
         assertEquals(OLD, Files.getLastModifiedTime(otherTarget.resolve("tree/a.txt")).toInstant());
         assertFalse(Files.exists(src.resolve("tree")));
      }
   }

   @Test
   void deletesAFolderTreePermanently() throws IOException {
      write(src.resolve("tree/a.txt"), "a", OLD);
      write(src.resolve("tree/sub/b.txt"), "b", OLD);
      Path single = write(src.resolve("single.txt"), "s", OLD);

      OperationResult result = run(new Operation.Delete(List.of(src.resolve("tree"), single)),
            automatic(ConflictAction.ABORT));

      assertEquals(Status.COMPLETED, result.status());
      assertFalse(Files.exists(src.resolve("tree")));
      assertFalse(Files.exists(single));
   }

   @Test
   void deletingALinkLeavesItsTarget() throws IOException {
      Path target = write(src.resolve("real/keep.txt"), "keep", OLD);
      Files.createSymbolicLink(src.resolve("link"), src.resolve("real"));

      run(new Operation.Delete(List.of(src.resolve("link"))), automatic(ConflictAction.ABORT));

      assertFalse(Files.exists(src.resolve("link"), LinkOption.NOFOLLOW_LINKS));
      assertEquals("keep", Files.readString(target));
   }

   @Test
   void deletingSomethingThatDoesNotExistFails() {
      OperationResult result = run(new Operation.Delete(List.of(src.resolve("nope"))),
            automatic(ConflictAction.ABORT));

      assertEquals(Status.FAILED, result.status());
   }

   @Test
   void makesADirectory() {
      OperationResult result = run(new Operation.MakeDirectory(dst.resolve("fresh")), automatic(ConflictAction.ABORT));

      assertEquals(Status.COMPLETED, result.status());
      assertTrue(Files.isDirectory(dst.resolve("fresh")));
   }

   @Test
   void makingAnExistingDirectoryIsReportedAsAnErrorToSkip() throws IOException {
      Files.createDirectories(dst.resolve("here"));
      Path file = write(dst.resolve("file"), "x", OLD);

      OperationResult result = run(new Operation.MakeDirectory(file),
            new RecordingInteraction(Resolution.of(ConflictAction.ABORT), ErrorAction.SKIP));

      assertEquals(Status.COMPLETED, result.status());
      assertEquals(1, result.failures().size());
      assertTrue(Files.isRegularFile(file));
   }

   @Test
   void renamesAnEntry() throws IOException {
      Path file = write(src.resolve("old.txt"), "x", OLD);

      OperationResult result = run(new Operation.Rename(file, "new.txt"), automatic(ConflictAction.ABORT));

      assertEquals(Status.COMPLETED, result.status());
      assertEquals("x", Files.readString(src.resolve("new.txt")));
      assertFalse(Files.exists(file));
   }

   @Test
   void rejectsInvalidNewNames() throws IOException {
      Path file = write(src.resolve("old.txt"), "x", OLD);

      for (String name : List.of("", "  ", "a/b", "a\\b", ".", "..", "old.txt")) {
         OperationResult result = run(new Operation.Rename(file, name), automatic(ConflictAction.ABORT));

         assertEquals(Status.FAILED, result.status(), "name '" + name + "'");
      }

      assertTrue(Files.exists(file));
   }

   @Test
   void renameOntoAnExistingNameAsksWhatToDo() throws IOException {
      Path file = write(src.resolve("a.txt"), "a", OLD);
      write(src.resolve("b.txt"), "b", OLD);

      run(new Operation.Rename(file, "b.txt"), automatic(ConflictAction.SKIP));
      assertEquals("b", Files.readString(src.resolve("b.txt")));
      assertTrue(Files.exists(file));

      run(new Operation.Rename(file, "b.txt"), automatic(ConflictAction.OVERWRITE));
      assertEquals("a", Files.readString(src.resolve("b.txt")));
      assertFalse(Files.exists(file));
   }

   @Test
   void progressEndsAtTheTotals() throws IOException {
      Path first = write(src.resolve("a"), "x".repeat(1000), OLD);
      Path second = write(src.resolve("b"), "y".repeat(500), OLD);
      List<Progress> reports = new ArrayList<>();

      engine.submit(new Operation.Copy(List.of(first, second), dst), automatic(ConflictAction.ABORT), reports::add)
            .result().join();

      Progress last = reports.get(reports.size() - 1);
      assertEquals(1500, last.bytesTotal());
      assertEquals(1500, last.bytesDone());
      assertEquals(2, last.stepsDone());
      assertEquals(1.0, last.fraction());
   }

   @Test
   void cancellingBeforeTheStartMeansNothingHappens() throws IOException {
      QueueExecutor executor = new QueueExecutor();
      OperationEngine queued = new OperationEngine(executor);
      Path file = write(src.resolve("a.txt"), "x", OLD);

      OperationJob job = queued.submit(new Operation.Copy(List.of(file), dst), automatic(ConflictAction.ABORT),
            IGNORE);
      job.cancel();
      executor.runAll();

      assertEquals(Status.CANCELLED, job.result().join().status());
      assertFalse(Files.exists(dst.resolve("a.txt")));
   }

   @Test
   void cancellingDuringACopyLeavesNoPartialFile() throws IOException {
      QueueExecutor executor = new QueueExecutor();
      OperationEngine queued = new OperationEngine(executor);
      Path file = src.resolve("big.bin");
      Files.write(file, new byte[2 * 1024 * 1024]);
      List<OperationJob> jobs = new ArrayList<>();
      ProgressListener cancelOnFirstBytes = progress -> cancelWhenBytesCopied(jobs, progress);

      jobs.add(queued.submit(new Operation.Copy(List.of(file), dst), automatic(ConflictAction.ABORT),
            cancelOnFirstBytes));
      executor.runAll();

      assertEquals(Status.CANCELLED, jobs.get(0).result().join().status());

      try (Stream<Path> remaining = Files.list(dst)) {
         assertEquals(List.of(), remaining.toList());
      }
   }

   @Test
   void jobsRunOneAtATimeInSubmissionOrder() {
      QueueExecutor executor = new QueueExecutor();
      OperationEngine queued = new OperationEngine(executor);

      OperationJob first = queued.submit(new Operation.MakeDirectory(dst.resolve("one")),
            automatic(ConflictAction.ABORT), IGNORE);
      OperationJob second = queued.submit(new Operation.MakeDirectory(dst.resolve("two")),
            automatic(ConflictAction.ABORT), IGNORE);

      assertFalse(first.result().isDone());
      executor.runOne();
      assertTrue(first.result().isDone());
      assertFalse(second.result().isDone());
      assertFalse(Files.exists(dst.resolve("two")));

      executor.runOne();
      assertTrue(second.result().isDone());
      assertTrue(Files.isDirectory(dst.resolve("two")));
   }

   private void cancelWhenBytesCopied(List<OperationJob> jobs, Progress progress) {
      if (progress.bytesDone() > 0) {
         jobs.forEach(OperationJob::cancel);
      }
   }

   private OperationResult run(Operation operation, Interaction interaction) {
      return engine.submit(operation, interaction, IGNORE).result().join();
   }

   private Interaction automatic(ConflictAction action) {
      return Interaction.automatic(action, ErrorAction.ABORT);
   }

   private Path write(Path file, String content, Instant modified) throws IOException {
      Files.createDirectories(file.getParent());
      Files.writeString(file, content);
      Files.setLastModifiedTime(file, FileTime.from(modified));

      return file;
   }

   private static final class RecordingInteraction implements Interaction {

      private final List<Conflict> conflicts = new ArrayList<>();
      private final List<IOException> errors = new ArrayList<>();
      private final Resolution resolution;
      private final Deque<ErrorAction> errorActions = new ArrayDeque<>();

      private RecordingInteraction(Resolution resolution, ErrorAction... errorActions) {
         this.resolution = resolution;
         this.errorActions.addAll(List.of(errorActions));
      }

      @Override
      public Resolution resolveConflict(Conflict conflict) {
         conflicts.add(conflict);

         return resolution;
      }

      @Override
      public ErrorAction handleError(Path path, IOException error) {
         errors.add(error);
         ErrorAction next = errorActions.poll();

         return next != null ? next : ErrorAction.ABORT;
      }
   }

   private static final class QueueExecutor implements Executor {

      private final Deque<Runnable> tasks = new ArrayDeque<>();

      @Override
      public void execute(Runnable task) {
         tasks.add(task);
      }

      private void runOne() {
         tasks.poll().run();
      }

      private void runAll() {
         while (!tasks.isEmpty()) {
            runOne();
         }
      }
   }
}
