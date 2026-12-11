package com.devlambda.mandorla.core.operation;

import java.nio.file.Path;
import java.time.Instant;

/**
 * An existing target in the way of a copy, move or rename, as shown to the user.
 */
public record Conflict(Path source, Path target, long sourceSize, Instant sourceModified, long targetSize,
      Instant targetModified, boolean targetIsDirectory) {
}
