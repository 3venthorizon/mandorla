package com.devlambda.mandorla.core.operation;

/**
 * An answer to a {@link Conflict}; with {@code applyToAll} the same action is used for the rest of the operation
 * without asking again.
 */
public record Resolution(ConflictAction action, boolean applyToAll) {

   public static Resolution of(ConflictAction action) {
      return new Resolution(action, false);
   }
}
