package com.devlambda.mandorla.core.operation;

/// `forAll` applies the choice to every later conflict of the same job.
public record Decision(Choice choice, boolean forAll) {

   public static final Decision CANCEL = new Decision(Choice.CANCEL, true);

   public enum Choice { REPLACE, KEEP_BOTH, SKIP, CANCEL }
}
