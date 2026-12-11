package com.devlambda.mandorla.core.operation;

/**
 * How to resolve a {@link Conflict}.
 */
public enum ConflictAction {
   OVERWRITE, SKIP, KEEP_BOTH, OVERWRITE_IF_NEWER, ABORT
}
