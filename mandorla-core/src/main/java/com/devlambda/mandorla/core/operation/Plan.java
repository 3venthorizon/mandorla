package com.devlambda.mandorla.core.operation;

import java.util.List;

/**
 * The steps of an operation, in execution order, with the total number of bytes to copy.
 */
record Plan(List<Step> steps, long totalBytes) {
}
