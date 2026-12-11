package com.devlambda.mandorla.ui;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.function.Supplier;

import javafx.application.Platform;

/**
 * Lets a worker thread ask the user something: runs the question on the JavaFX thread and waits for the answer.
 */
final class FxCalls {

   private FxCalls() {
   }

   /**
    * Runs {@code action} on the JavaFX thread and returns its result; runs it directly when already on that thread.
    *
    * @throws InterruptedException if the waiting thread is interrupted (the application is closing)
    */
   static <T> T onFxThread(Supplier<T> action) throws InterruptedException {
      if (Platform.isFxApplicationThread()) {
         return action.get();
      }

      CompletableFuture<T> future = new CompletableFuture<>();
      Platform.runLater(() -> complete(future, action));

      try {
         return future.get();
      } catch (ExecutionException e) {
         throw new IllegalStateException(e.getCause());
      }
   }

   private static <T> void complete(CompletableFuture<T> future, Supplier<T> action) {
      try {
         future.complete(action.get());
      } catch (RuntimeException e) {
         future.completeExceptionally(e);
      }
   }
}
