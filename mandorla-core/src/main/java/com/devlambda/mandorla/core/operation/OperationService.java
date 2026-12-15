package com.devlambda.mandorla.core.operation;

import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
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

/// Runs jobs on `io`. Copy, move and delete queue up one after the other; renaming and creating a folder run at
/// once, so they never wait for a long copy. Public methods and listener calls happen on the `ui` thread.
public final class OperationService {

   private final Executor io;
   private final Executor ui;
   private final Trash trash;
   private final Prompts prompts;
   private final Deque<Job> queue = new ArrayDeque<>();
   private final List<Consumer<Job>> finishedListeners = new ArrayList<>();
   private final List<Runnable> queueListeners = new ArrayList<>();
   private Job running;
   private CompletableFuture<Decision> pendingAnswer;

   public OperationService(Executor io, Executor ui, Trash trash, Prompts prompts) {
      this.io = io;
      this.ui = ui;
      this.trash = trash;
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
         case NEW_FOLDER, RENAME -> io.execute(() -> execute(job));
         default -> enqueue(job);
      }
   }

   /// Finds out which of the paths the trash cannot take, and why.
   public void checkTrash(List<Path> paths, Consumer<Map<Path, String>> result) {
      io.execute(() -> findObjections(paths, result));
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
         if (pendingAnswer != null) {
            pendingAnswer.complete(Decision.CANCEL);
         }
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
         case TRASH -> trash(job);
         case DELETE -> new Deletion(job).run();
         case NEW_FOLDER -> Files.createDirectory(job.target().resolve(job.name()));
         case RENAME -> rename(job.sources().getFirst(), job.target().resolve(job.name()));
         default -> throw new IllegalArgumentException(job.kind().name());
      }
   }

   private void trash(Job job) {
      job.addTotal(job.sources().size());
      for (Path source : job.sources()) {
         job.checkCancelled();
         try {
            trash.moveToTrash(source);
         } catch (IOException | RuntimeException e) {
            job.fail(source, e);
         }
         job.advance(1);
      }
   }

   /// `ATOMIC_MOVE` because a plain move ignores a change of letter case on Windows. It also replaces silently,
   /// hence the check.
   private static void rename(Path source, Path target) throws IOException {
      if (Files.exists(target, LinkOption.NOFOLLOW_LINKS) && !Files.isSameFile(source, target)) {
         throw new FileAlreadyExistsException(target.toString());
      }
      Files.move(source, target, StandardCopyOption.ATOMIC_MOVE);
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
