package com.devlambda.mandorla.core.operation;

import java.nio.file.Path;

/**
 * Progress of a running operation. Items are plan steps (one per file or folder); the byte totals cover copied
 * file contents.
 */
public record Progress(int stepsDone, int stepsTotal, long bytesDone, long bytesTotal, Path current) {

   /** Completed fraction from 0 to 1, by bytes when there are any, otherwise by steps. */
   public double fraction() {
      if (bytesTotal > 0) {
         return Math.min(1.0, (double) bytesDone / bytesTotal);
      }

      return stepsTotal > 0 ? (double) stepsDone / stepsTotal : 1.0;
   }
}
