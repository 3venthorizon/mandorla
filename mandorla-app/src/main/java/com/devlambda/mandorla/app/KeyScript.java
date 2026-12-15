package com.devlambda.mandorla.app;

import com.devlambda.mandorla.core.command.KeyChord;
import javafx.animation.PauseTransition;
import javafx.event.Event;
import javafx.event.EventTarget;
import javafx.event.EventType;
import javafx.scene.Scene;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.util.Duration;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

/// Presses keys one by one, so the running app can be checked without a person at the keyboard.
final class KeyScript {

   private static final Duration PAUSE = Duration.millis(700);
   private static final KeyChord NO_KEY = KeyChord.parse("UNDEFINED");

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
}
