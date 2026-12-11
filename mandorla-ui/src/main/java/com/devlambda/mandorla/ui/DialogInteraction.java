package com.devlambda.mandorla.ui;

import java.io.IOException;
import java.nio.file.Path;

import com.devlambda.mandorla.core.operation.Conflict;
import com.devlambda.mandorla.core.operation.ConflictAction;
import com.devlambda.mandorla.core.operation.ErrorAction;
import com.devlambda.mandorla.core.operation.Interaction;
import com.devlambda.mandorla.core.operation.Resolution;

import javafx.stage.Window;

/**
 * Answers an operation's questions with dialogs. The operation's worker thread blocks until the user has answered;
 * if it is interrupted meanwhile (the application is closing) the operation is aborted.
 */
final class DialogInteraction implements Interaction {

   private final Window owner;

   DialogInteraction(Window owner) {
      this.owner = owner;
   }

   @Override
   public Resolution resolveConflict(Conflict conflict) {
      try {
         return FxCalls.onFxThread(() -> Dialogs.resolveConflict(owner, conflict));
      } catch (InterruptedException e) {
         Thread.currentThread().interrupt();

         return Resolution.of(ConflictAction.ABORT);
      }
   }

   @Override
   public ErrorAction handleError(Path path, IOException error) {
      try {
         return FxCalls.onFxThread(() -> Dialogs.handleError(owner, path, error));
      } catch (InterruptedException e) {
         Thread.currentThread().interrupt();

         return ErrorAction.ABORT;
      }
   }
}
