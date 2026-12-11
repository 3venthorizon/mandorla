package com.devlambda.mandorla.core.panel;

import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Optional;

/**
 * Back and forward stacks of visited locations.
 */
final class NavigationHistory {

   private final Deque<Path> backStack = new ArrayDeque<>();
   private final Deque<Path> forwardStack = new ArrayDeque<>();

   Optional<Path> peekBack() {
      return Optional.ofNullable(backStack.peek());
   }

   Optional<Path> peekForward() {
      return Optional.ofNullable(forwardStack.peek());
   }

   /** Records a normal navigation away from {@code from}; this discards the forward stack. */
   void visit(Path from) {
      backStack.push(from);
      forwardStack.clear();
   }

   void moveBack(Path from) {
      backStack.pop();

      if (from != null) {
         forwardStack.push(from);
      }
   }

   void moveForward(Path from) {
      forwardStack.pop();

      if (from != null) {
         backStack.push(from);
      }
   }
}
