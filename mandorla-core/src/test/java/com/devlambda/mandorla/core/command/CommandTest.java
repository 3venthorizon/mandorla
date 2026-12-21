package com.devlambda.mandorla.core.command;

import com.devlambda.mandorla.core.fs.FileOpener;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CommandTest {

   @Test
   void chordsParseAndDisplay() {
      KeyChord chord = KeyChord.parse("Mod+Shift+p");
      assertEquals(new KeyChord("P", true, true, false), chord);
      assertEquals("Ctrl+Shift+P", chord.display());
      assertEquals("Backspace", KeyChord.parse("BACK_SPACE").display());
   }

   @Test
   void everyDefaultKeyFindsItsCommand() {
      FileOpener ignore = f -> { };
      CommandRegistry registry = DefaultCommands.create(ignore);
      registry.all().forEach(c -> c.keys().forEach(k -> assertEquals(c, registry.forKey(k).orElseThrow())));
      assertEquals(DefaultCommands.COPY, registry.forKey(KeyChord.parse("Mod+C")).orElseThrow().id());
      assertEquals(DefaultCommands.MARK_INVERT, registry.forKey(KeyChord.parse("Mod+I")).orElseThrow().id());
      assertEquals(DefaultCommands.MARK_INVERT, registry.forKey(KeyChord.parse("MULTIPLY")).orElseThrow().id());
   }

   @Test
   void plannedCommandsAreDisabledAndDoNotRun() {
      Command planned = Command.planned("x", "X", "copy", List.of());
      assertFalse(planned.isEnabled(null));
      assertFalse(planned.run(null));
   }

   @Test
   void reRegisteringReplacesKeys() {
      CommandRegistry registry = new CommandRegistry();
      registry.register(Command.planned("x", "X", "copy", List.of(KeyChord.parse("F1"))));
      registry.register(Command.planned("x", "X", "copy", List.of(KeyChord.parse("F2"))));
      assertTrue(registry.forKey(KeyChord.parse("F1")).isEmpty());
      assertTrue(registry.forKey(KeyChord.parse("F2")).isPresent());
   }
}
