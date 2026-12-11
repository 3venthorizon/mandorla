package com.devlambda.mandorla.core.operation;

/**
 * Receives progress reports on the worker thread; reports for the bytes of a running copy are throttled.
 */
@FunctionalInterface
public interface ProgressListener {

   void report(Progress progress);
}
