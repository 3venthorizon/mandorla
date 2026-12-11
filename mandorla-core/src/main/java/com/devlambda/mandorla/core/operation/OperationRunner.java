package com.devlambda.mandorla.core.operation;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.DirectoryNotEmptyException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;

import com.devlambda.mandorla.core.operation.OperationResult.Failure;
import com.devlambda.mandorla.core.operation.OperationResult.Status;

/**
 * Executes a {@link Plan} step by step on the calling thread. File contents are written to a temporary part-file
 * next to the target and moved into place when complete, so a failed, cancelled or overwriting copy never leaves a
 * half-written target behind.
 */
final class OperationRunner {

   private static final int BUFFER_SIZE = 256 * 1024;
   private static final long PROGRESS_INTERVAL_NANOS = 50_000_000L;
   private static final String PART_SUFFIX = ".mandorla-part";

   private final Plan plan;
   private final Interaction interaction;
   private final ProgressListener progress;
   private final BooleanSupplier cancelled;
   private final Set<Path> notCopied = new HashSet<>();
   private final List<Failure> failures = new ArrayList<>();

   private ConflictAction stickyConflictAction;
   private boolean skipAllErrors;
   private int stepsDone;
   private int stepsSkipped;
   private long bytesDone;
   private long lastReport = System.nanoTime() - PROGRESS_INTERVAL_NANOS;

   OperationRunner(Plan plan, Interaction interaction, ProgressListener progress, BooleanSupplier cancelled) {
      this.plan = plan;
      this.interaction = interaction;
      this.progress = progress;
      this.cancelled = cancelled;
   }

   OperationResult run() {
      try {
         for (Step step : plan.steps()) {
            checkCancelled();
            executeWithErrorHandling(step);
            stepsDone++;
            report(pathOf(step), false);
         }
      } catch (AbortException e) {
         return result(Status.CANCELLED);
      }

      report(null, true);

      return result(Status.COMPLETED);
   }

   private OperationResult result(Status status) {
      return new OperationResult(status, stepsDone, stepsSkipped, List.copyOf(failures));
   }

   private void executeWithErrorHandling(Step step) {
      boolean retry = true;

      while (retry) {
         retry = false;

         try {
            execute(step);
         } catch (IOException e) {
            retry = handleError(step, e);
         }
      }
   }

   /** Returns true if the step should be tried again. */
   private boolean handleError(Step step, IOException error) {
      Path path = pathOf(step);
      ErrorAction action = skipAllErrors ? ErrorAction.SKIP : interaction.handleError(path, error);

      if (action == ErrorAction.RETRY) {
         return true;
      }

      if (action == ErrorAction.ABORT) {
         throw new AbortException();
      }

      skipAllErrors = skipAllErrors || action == ErrorAction.SKIP_ALL;
      failures.add(new Failure(path, String.valueOf(error.getMessage())));
      stepsSkipped++;

      if (step instanceof Step.CopyEntry copy) {
         notCopied.add(copy.source());
      }

      return false;
   }

   private void execute(Step step) throws IOException {
      switch (step) {
         case Step.CreateDirectory create -> createDirectory(create.target());
         case Step.CopyEntry copy -> copy(copy);
         case Step.MoveEntry move -> move(move);
         case Step.DeleteEntry delete -> delete(delete);
      }
   }

   private void createDirectory(Path target) throws IOException {
      if (!Files.isDirectory(target, LinkOption.NOFOLLOW_LINKS)) {
         Files.createDirectory(target);
      }
   }

   private void copy(Step.CopyEntry step) throws IOException {
      Path destination = destinationFor(step.source(), step.target());

      if (destination == null) {
         notCopied.add(step.source());
         stepsSkipped++;
         bytesDone += step.size();

         return;
      }

      long bytesBefore = bytesDone;

      try {
         copyEntry(step.source(), destination);
      } catch (IOException e) {
         bytesDone = bytesBefore;
         throw e;
      }
   }

   private void copyEntry(Path source, Path destination) throws IOException {
      if (Files.isSymbolicLink(source)) {
         Files.deleteIfExists(destination);
         Files.createSymbolicLink(destination, Files.readSymbolicLink(source));

         return;
      }

      Path part = destination.resolveSibling(destination.getFileName() + PART_SUFFIX);

      try {
         copyBytes(source, part);
         Files.setLastModifiedTime(part, Files.getLastModifiedTime(source));
         Files.move(part, destination, StandardCopyOption.REPLACE_EXISTING);
      } catch (IOException | RuntimeException e) {
         discard(part);
         throw e;
      }
   }

   private void copyBytes(Path source, Path part) throws IOException {
      try (InputStream in = Files.newInputStream(source);
            OutputStream out = Files.newOutputStream(part, StandardOpenOption.CREATE,
                  StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE)) {
         byte[] buffer = new byte[BUFFER_SIZE];
         int read = in.read(buffer);

         while (read >= 0) {
            checkCancelled();
            out.write(buffer, 0, read);
            bytesDone += read;
            report(source, false);
            read = in.read(buffer);
         }
      }
   }

   private void discard(Path part) {
      try {
         Files.deleteIfExists(part);
      } catch (IOException e) {
         // Nothing more can be done about a leftover part-file; the original failure is the one to report.
      }
   }

   private void move(Step.MoveEntry step) throws IOException {
      Path destination = isSameEntry(step.source(), step.target())
            ? step.target()
            : destinationFor(step.source(), step.target());

      if (destination == null) {
         stepsSkipped++;

         return;
      }

      Files.move(step.source(), destination, StandardCopyOption.REPLACE_EXISTING);
   }

   /** True for a rename that only changes the case of a name on a case-insensitive file system. */
   private boolean isSameEntry(Path source, Path target) throws IOException {
      return Files.exists(target, LinkOption.NOFOLLOW_LINKS) && Files.isSameFile(source, target);
   }

   private void delete(Step.DeleteEntry step) throws IOException {
      Path path = step.path();

      if (step.afterCopy() && notCopied.contains(path)) {
         stepsSkipped++;

         return;
      }

      try {
         Files.delete(path);
      } catch (DirectoryNotEmptyException e) {
         if (!step.afterCopy()) {
            throw e;
         }

         stepsSkipped++;
      }
   }

   /**
    * Where {@code source} should be written: {@code target} itself when it is free or may be replaced, another name
    * when both are kept, or null when this step is to be skipped.
    */
   private Path destinationFor(Path source, Path target) throws IOException {
      if (!Files.exists(target, LinkOption.NOFOLLOW_LINKS)) {
         return target;
      }

      ConflictAction action = stickyConflictAction != null ? stickyConflictAction : askConflict(source, target);

      return switch (action) {
         case OVERWRITE -> target;
         case SKIP -> null;
         case KEEP_BOTH -> uniqueSibling(target);
         case OVERWRITE_IF_NEWER -> isNewer(source, target) ? target : null;
         case ABORT -> throw new AbortException();
      };
   }

   private ConflictAction askConflict(Path source, Path target) throws IOException {
      BasicFileAttributes sourceAttributes = Files.readAttributes(source, BasicFileAttributes.class,
            LinkOption.NOFOLLOW_LINKS);
      BasicFileAttributes targetAttributes = Files.readAttributes(target, BasicFileAttributes.class,
            LinkOption.NOFOLLOW_LINKS);
      Conflict conflict = new Conflict(source, target, sourceAttributes.size(),
            sourceAttributes.lastModifiedTime().toInstant(), targetAttributes.size(),
            targetAttributes.lastModifiedTime().toInstant(), targetAttributes.isDirectory());
      Resolution resolution = interaction.resolveConflict(conflict);

      if (resolution.applyToAll()) {
         stickyConflictAction = resolution.action();
      }

      return resolution.action();
   }

   private boolean isNewer(Path source, Path target) throws IOException {
      Instant sourceModified = Files.getLastModifiedTime(source).toInstant();
      Instant targetModified = Files.getLastModifiedTime(target).toInstant();

      return sourceModified.isAfter(targetModified);
   }

   /** "name.ext" becomes "name (2).ext", "name (3).ext" and so on, the first one that is free. */
   private Path uniqueSibling(Path target) {
      String name = target.getFileName().toString();
      int dot = name.lastIndexOf('.');
      String base = dot > 0 ? name.substring(0, dot) : name;
      String extension = dot > 0 ? name.substring(dot) : "";
      int number = 2;
      Path candidate = target.resolveSibling(base + " (" + number + ")" + extension);

      while (Files.exists(candidate, LinkOption.NOFOLLOW_LINKS)) {
         number++;
         candidate = target.resolveSibling(base + " (" + number + ")" + extension);
      }

      return candidate;
   }

   private void checkCancelled() {
      if (cancelled.getAsBoolean()) {
         throw new AbortException();
      }
   }

   private void report(Path current, boolean force) {
      long now = System.nanoTime();

      if (force || now - lastReport >= PROGRESS_INTERVAL_NANOS) {
         lastReport = now;
         progress.report(new Progress(stepsDone, plan.steps().size(), bytesDone, plan.totalBytes(), current));
      }
   }

   private Path pathOf(Step step) {
      return switch (step) {
         case Step.CreateDirectory create -> create.target();
         case Step.CopyEntry copy -> copy.source();
         case Step.MoveEntry move -> move.source();
         case Step.DeleteEntry delete -> delete.path();
      };
   }

   /** Unwinds the run when the user cancels or aborts. */
   private static final class AbortException extends RuntimeException {

      private static final long serialVersionUID = 1L;

      private AbortException() {
         super(null, null, false, false);
      }
   }
}
