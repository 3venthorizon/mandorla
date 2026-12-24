package com.devlambda.mandorla.ui.view;

import javafx.animation.AnimationTimer;

/// Runs an action once the time for a double click has passed, unless it is stopped before. Only time in which the
/// window responds counts: while it is busy, a second click waits to be handled, and must not come too late for that.
final class ClickDelay extends AnimationTimer {

   private static final long DELAY_NANOS = 500_000_000L;
   /// The most that one frame counts for, however long it took.
   private static final long FRAME_NANOS = 50_000_000L;

   private final Runnable action;
   private long last;
   private long passed;

   ClickDelay(Runnable action) {
      this.action = action;
   }

   /// From the beginning, also while it runs.
   @Override
   public void start() {
      last = 0;
      passed = 0;
      super.start();
   }

   @Override
   public void handle(long now) {
      if (last != 0) passed += Math.min(now - last, FRAME_NANOS);
      last = now;
      if (passed < DELAY_NANOS) return;
      stop();
      action.run();
   }
}
