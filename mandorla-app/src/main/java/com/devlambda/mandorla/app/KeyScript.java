package com.devlambda.mandorla.app;

import com.devlambda.mandorla.core.command.KeyChord;
import javafx.animation.PauseTransition;
import javafx.event.Event;
import javafx.event.EventTarget;
import javafx.event.EventType;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.util.Duration;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

/// Presses keys one by one, so the running app can be checked without a person at the keyboard. `=text` types,
/// `@x:y` clicks at that point of the window, and `@x:y>x:y` drags from one point to the other.
final class KeyScript {

   private static final Duration PAUSE = Duration.millis(700);
   private static final KeyChord NO_KEY = KeyChord.parse("UNDEFINED");
   private static final int DRAG_STEPS = 12;

   private final Scene scene;
   private final Deque<String> steps;

   KeyScript(Scene scene, String steps) {
      this.scene = scene;
      this.steps = new ArrayDeque<>(steps.isEmpty() ? List.of() : List.of(steps.split(",")));
   }

   void play(Runnable finished) {
      if (steps.isEmpty()) {
         finished.run();
         return;
      }
      String step = steps.remove();
      if (step.startsWith("=")) {
         step.substring(1).chars().forEach(c -> fire(KeyEvent.KEY_TYPED, Character.toString(c), NO_KEY));
      } else if (step.startsWith("@")) {
         mouse(step.substring(1));
      } else {
         fire(KeyEvent.KEY_PRESSED, "", KeyChord.parse(step));
      }
      PauseTransition pause = new PauseTransition(PAUSE);
      pause.setOnFinished(e -> play(finished));
      pause.play();
   }

   private void fire(EventType<KeyEvent> type, String character, KeyChord key) {
      EventTarget target = scene.getFocusOwner() == null ? scene : scene.getFocusOwner();
      Event.fireEvent(target, new KeyEvent(type, character, character, KeyCode.valueOf(key.key()),
            key.shift(), key.mod(), key.alt(), false));
   }

   /// As the toolkit does, every event of a drag goes to the node that was pressed.
   private void mouse(String points) {
      String[] ends = points.split(">");
      Point2D from = point(ends[0]);
      Point2D to = ends.length > 1 ? point(ends[1]) : from;
      Node target = pick(scene.getRoot(), from);
      if (target == null) return;
      press(MouseEvent.MOUSE_PRESSED, target, from, 1, true);
      for (int i = 1; i <= DRAG_STEPS && !to.equals(from); i++) {
         press(MouseEvent.MOUSE_DRAGGED, target, from.add(to.subtract(from).multiply((double) i / DRAG_STEPS)), 0,
               true);
      }
      press(MouseEvent.MOUSE_RELEASED, target, to, 1, false);
      if (to.equals(from)) press(MouseEvent.MOUSE_CLICKED, target, to, 1, false);
   }

   private static void press(EventType<MouseEvent> type, Node target, Point2D at, int clicks, boolean down) {
      Event.fireEvent(target, new MouseEvent(type, at.getX(), at.getY(), at.getX(), at.getY(), MouseButton.PRIMARY,
            clicks, false, false, false, false, down, false, false, false, false, true, null));
   }

   private static Point2D point(String text) {
      String[] parts = text.split(":");
      return new Point2D(Double.parseDouble(parts[0]), Double.parseDouble(parts[1]));
   }

   /// The topmost node under the point that takes the mouse.
   private static Node pick(Node node, Point2D at) {
      if (!node.isVisible() || node.isMouseTransparent() || node.isDisabled()) return null;
      Point2D local = node.sceneToLocal(at);
      if (local == null || !node.getBoundsInLocal().contains(local)) return null;
      if (node instanceof Parent parent) {
         List<Node> children = parent.getChildrenUnmodifiable();
         for (int i = children.size() - 1; i >= 0; i--) {
            Node hit = pick(children.get(i), at);
            if (hit != null) return hit;
         }
         if (!node.isPickOnBounds()) return null;
      }
      return node;
   }
}
