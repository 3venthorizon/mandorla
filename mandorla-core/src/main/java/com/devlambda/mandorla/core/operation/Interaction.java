package com.devlambda.mandorla.core.operation;

import java.io.IOException;
import java.nio.file.Path;

/**
 * Decisions a running operation needs from the user. Both methods are called on the worker thread that runs the
 * operation and may block until the user has answered; the operation waits.
 */
public interface Interaction {

   /** Answers every conflict and error with the same action, without asking anyone. */
   static Interaction automatic(ConflictAction conflictAction, ErrorAction errorAction) {
      return new Automatic(conflictAction, errorAction);
   }

   Resolution resolveConflict(Conflict conflict);

   ErrorAction handleError(Path path, IOException error);

   /** See {@link Interaction#automatic}. */
   record Automatic(ConflictAction conflictAction, ErrorAction errorAction) implements Interaction {

      @Override
      public Resolution resolveConflict(Conflict conflict) {
         return Resolution.of(conflictAction);
      }

      @Override
      public ErrorAction handleError(Path path, IOException error) {
         return errorAction;
      }
   }
}
