package com.devlambda.mandorla.core.operation;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.Executor;

/**
 * Runs operations one at a time, in the order they were submitted; copying in parallel on one disk is slower than
 * copying in turn. Each operation runs on the given executor (virtual threads in the application).
 */
public class OperationEngine {

   private final Executor executor;
   private final Deque<OperationJob> queue = new ArrayDeque<>();

   private boolean running;

   public OperationEngine(Executor executor) {
      this.executor = executor;
   }

   /**
    * Queues an operation. The {@code interaction} and {@code progress} callbacks run on the worker thread, not the
    * caller's.
    */
   public OperationJob submit(Operation operation, Interaction interaction, ProgressListener progress) {
      OperationJob job = new OperationJob(operation, interaction, progress);

      synchronized (this) {
         queue.add(job);
         startNext();
      }

      return job;
   }

   private void startNext() {
      OperationJob next = running ? null : queue.poll();

      if (next != null) {
         running = true;
         executor.execute(() -> runAndContinue(next));
      }
   }

   private void runAndContinue(OperationJob job) {
      try {
         job.run();
      } finally {
         synchronized (this) {
            running = false;
            startNext();
         }
      }
   }
}
