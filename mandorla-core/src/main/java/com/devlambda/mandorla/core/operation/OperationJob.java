package com.devlambda.mandorla.core.operation;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;

import com.devlambda.mandorla.core.operation.OperationResult.Failure;
import com.devlambda.mandorla.core.operation.OperationResult.Status;

/**
 * Handle on a submitted operation. Cancelling a queued job means it never starts; cancelling a running one stops it
 * after the current step (or within a copied file's next buffer).
 */
public final class OperationJob {

   private final Operation operation;
   private final Interaction interaction;
   private final ProgressListener progress;
   private final AtomicBoolean cancelled = new AtomicBoolean();
   private final CompletableFuture<OperationResult> result = new CompletableFuture<>();

   OperationJob(Operation operation, Interaction interaction, ProgressListener progress) {
      this.operation = operation;
      this.interaction = interaction;
      this.progress = progress;
   }

   public Operation operation() {
      return operation;
   }

   public void cancel() {
      cancelled.set(true);
   }

   public boolean isCancelled() {
      return cancelled.get();
   }

   /** Completes when the operation ended, whatever the outcome; completes exceptionally only on a bug. */
   public CompletableFuture<OperationResult> result() {
      return result;
   }

   /** Plans and runs the operation on the calling thread. */
   void run() {
      if (cancelled.get()) {
         result.complete(new OperationResult(Status.CANCELLED, 0, 0, List.of()));

         return;
      }

      try {
         Plan plan = OperationPlanner.plan(operation);
         result.complete(new OperationRunner(plan, interaction, progress, cancelled::get).run());
      } catch (IOException | IllegalArgumentException e) {
         Failure failure = new Failure(null, String.valueOf(e.getMessage()));
         result.complete(new OperationResult(Status.FAILED, 0, 0, List.of(failure)));
      } catch (RuntimeException e) {
         result.completeExceptionally(e);
      }
   }
}
