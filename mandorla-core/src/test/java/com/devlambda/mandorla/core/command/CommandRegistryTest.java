package com.devlambda.mandorla.core.command;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

class CommandRegistryTest {

   private static final Runnable NO_ACTION = () -> { };

   private final CommandRegistry registry = new CommandRegistry();

   @Test
   void parsesPlainKey() {
      assertEquals(new KeyBinding(false, false, false, "F5"), KeyBinding.parse("F5"));
   }

   @Test
   void parsesModifiersInAnyOrderAndCase() {
      KeyBinding expected = new KeyBinding(true, true, false, "P");

      assertEquals(expected, KeyBinding.parse("Mod+Shift+P"));
      assertEquals(expected, KeyBinding.parse("shift+mod+p"));
   }

   @Test
   void bindingPrintsInCanonicalOrder() {
      assertEquals("Mod+Shift+Alt+X", KeyBinding.parse("alt+shift+mod+x").toString());
   }

   @Test
   void unknownModifierIsRejected() {
      assertThrows(IllegalArgumentException.class, () -> KeyBinding.parse("Super+X"));
   }

   @Test
   void findsCommandsByIdAndBinding() {
      Command copy = Command.of("file.copy", "Copy", NO_ACTION, "F5", "Mod+C");
      registry.register(copy);

      assertEquals(copy, registry.find("file.copy").orElseThrow());
      assertEquals(copy, registry.find(KeyBinding.parse("F5")).orElseThrow());
      assertEquals(copy, registry.find(KeyBinding.parse("Mod+C")).orElseThrow());
      assertTrue(registry.find("missing").isEmpty());
      assertTrue(registry.find(KeyBinding.parse("F6")).isEmpty());
   }

   @Test
   void duplicateIdIsRejected() {
      registry.register(Command.of("a", "A", NO_ACTION, "F1"));

      assertThrows(IllegalArgumentException.class, () -> registry.register(Command.of("a", "A2", NO_ACTION, "F2")));
   }

   @Test
   void duplicateBindingIsRejectedAndLeavesRegistryUnchanged() {
      registry.register(Command.of("a", "A", NO_ACTION, "F1"));

      assertThrows(IllegalArgumentException.class, () -> registry.register(Command.of("b", "B", NO_ACTION, "F1")));
      assertTrue(registry.find("b").isEmpty());
      assertEquals(1, registry.all().size());
   }

   @Test
   void disabledCommandDoesNotRun() {
      AtomicInteger runs = new AtomicInteger();
      Command command = Command.of("a", "A", runs::incrementAndGet, "F1").enabledWhen(() -> false);

      assertFalse(command.run());
      assertEquals(0, runs.get());
   }

   @Test
   void enabledCommandRuns() {
      AtomicInteger runs = new AtomicInteger();
      Command command = Command.of("a", "A", runs::incrementAndGet, "F1");

      assertTrue(command.run());
      assertEquals(1, runs.get());
   }
}
