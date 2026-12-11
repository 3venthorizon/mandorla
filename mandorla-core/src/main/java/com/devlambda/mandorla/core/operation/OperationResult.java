package com.devlambda.mandorla.core.operation;

import java.nio.file.Path;
import java.util.List;

/**
 * How an operation ended. {@code failures} lists the steps that were skipped because of errors; an operation with
 * failures still has status {@link Status#COMPLETED}. {@code stepsSkipped} also counts steps skipped on request
 * (conflicts answered with skip).
 */
public record OperationResult(Status status, int stepsDone, int stepsSkipped, List<Failure> failures) {

   public enum Status {
      COMPLETED, CANCELLED, FAILED
   }

   /** A step that could not be done, or, for a failed plan, the reason ({@code path} may then be null). */
   public record Failure(Path path, String message) {
   }
}
