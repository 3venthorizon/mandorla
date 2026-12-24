package com.devlambda.mandorla.core.operation;

import com.devlambda.mandorla.core.fs.AttributeEditor;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.function.Consumer;

/// Runs jobs on `io`. Copy, move and delete queue up one after the other; the others run at
/// once, so they never wait for a long copy. Public methods and listener calls happen on the `ui` thread.
public final class OperationService {

   private final Executor io;
   private final Executor ui;
   private final Trash trash;
   private final AttributeEditor attributes;
   private final Prompts prompts;
   private final Deque<Job> queue = new ArrayDeque<>();
   private final List<Consumer<Job>> finishedListeners = new ArrayList<>();
   private final List<Runnable> queueListeners = new ArrayList<>();
   private Job running;
   private CompletableFuture<Decision> pendingAnswer;

   public OperationService(Executor io, Executor ui, Trash trash, AttributeEditor attributes, Prompts prompts) {
      this.io = io;
      this.ui = ui;
      this.trash = trash;
      this.attributes = attributes;
      this.prompts = prompts;
   }

   public void onFinished(Consumer<Job> listener) {
      finishedListeners.add(listener);
   }

   public void onQueueChanged(Runnable listener) {
      queueListeners.add(listener);
   }

   public Optional<Job> running() {
      return Optional.ofNullable(running);
   }

   public int waiting() {
      return queue.size();
   }

   public void start(Job job) {
      switch (job.kind()) {
         case NEW_FOLDER, RENAME, ATTRIBUTES, PROPERTIES -> io.execute(() -> execute(job));
         default -> enqueue(job);
      }
   }

   String trashName() {
      return trash.name();
   }

   /// Finds out which of the paths the trash cannot take, and why.
   public void checkTrash(List<Path> paths, Consumer<Map<Path, String>> result) {
      io.execute(() -> findObjections(paths, result));
   }

   /// Finds out which copies the trash cannot take, and why, should this copy job be undone.
   void checkUndo(Job copy, Consumer<Map<Path, String>> result) {
      io.execute(() -> findObjections(new CopiesToRemove(copy).removable(), result));
   }

   private void findObjections(List<Path> paths, Consumer<Map<Path, String>> result) {
      Map<Path, String> objections = new LinkedHashMap<>();
      for (Path path : paths) {
         trash.objection(path).ifPresent(reason -> objections.put(path, reason));
      }
      ui.execute(() -> result.accept(objections));
   }

   public void cancelRunning() {
      if (running != null) {
         running.cancel();
         if (pendingAnswer != null) pendingAnswer.complete(Decision.CANCEL);
      }
   }

   private void enqueue(Job job) {
      queue.add(job);
      startNext();
   }

   private void startNext() {
      if (running == null && !queue.isEmpty()) {
         Job next = queue.remove();
         running = next;
         io.execute(() -> execute(next));
      }
      queueListeners.forEach(Runnable::run);
   }

   private void execute(Job job) {
      try {
         perform(job);
      } catch (CancellationException e) {
         job.cancel();
      } catch (IOException | RuntimeException e) {
         job.fail(job.sources().isEmpty() ? job.target().resolve(job.name()) : job.sources().getFirst(), e);
      } finally {
         ui.execute(() -> finished(job));
      }
   }

   private void perform(Job job) throws IOException {
      switch (job.kind()) {
         case COPY, MOVE -> new Transfer(job, c -> ask(job, c)).run();
         case TRASH -> trash(job, job.sources());
         case DELETE -> new Deletion(job).run(job.sources());
         case NEW_FOLDER -> createFolder(job);
         case RENAME -> rename(job);
         case ATTRIBUTES -> new AttributeChanger(job, attributes).run();
         case PROPERTIES -> new PropertyChanger(job).run();
         case UNDO -> undo(job);
         default -> throw new IllegalArgumentException(job.kind().name());
      }
   }

   private static void createFolder(Job job) throws IOException {
      Path folder = job.target().resolve(job.name());
      Files.createDirectory(folder);
      job.steps().add(new Step.Created(folder));
   }

   private static void rename(Job job) throws IOException {
      Path source = job.sources().getFirst();
      Path target = job.target().resolve(job.name());
      Transfer.requireFree(source, target);
      if (!Transfer.rename(source, target)) throw new IOException("Could not be renamed");
      job.steps().add(new Step.Moved(source, target, 0, false));
   }

   private void undo(Job job) {
      if (job.original().kind() != Job.Kind.COPY) {
         new MoveBack(job, new AttributeChanger(job, attributes)).run();
         return;
      }
      CopiesToRemove copies = new CopiesToRemove(job.original());
      copies.kept().forEach((path, reason) -> job.fail(path, new IOException(reason)));
      List<Path> removable = copies.removable();
      trash(job,
            removable.stream()
                  .filter(p -> !job.permanent().contains(p))
                  .toList());
      new Deletion(job).run(
            removable.stream()
                  .filter(job.permanent()::contains)
                  .toList());
   }

   private void trash(Job job, List<Path> paths) {
      job.addTotal(paths.size());
      for (Path source : paths) {
         job.checkCancelled();
         try {
            trash.moveToTrash(source);
         } catch (IOException | RuntimeException e) {
            job.fail(source, e);
         }
         job.advance(1);
      }
   }

   /// Blocks the worker, not the UI, until the user answers.
   private Decision ask(Job job, Conflict conflict) {
      CompletableFuture<Decision> answer = new CompletableFuture<>();
      ui.execute(() -> show(job, conflict, answer));
      try {
         return answer.get();
      } catch (InterruptedException e) {
         Thread.currentThread().interrupt();
         return Decision.CANCEL;
      } catch (ExecutionException e) {
         throw new IllegalStateException(e);
      }
   }

   private void show(Job job, Conflict conflict, CompletableFuture<Decision> answer) {
      if (job.cancelled()) {
         answer.complete(Decision.CANCEL);
         return;
      }
      pendingAnswer = answer;
      prompts.conflict(job.side().opposite(), conflict, answer);
   }

   private void finished(Job job) {
      if (job == running) {
         running = null;
         pendingAnswer = null;
      }
      finishedListeners.forEach(l -> l.accept(job));
      startNext();
   }
}
