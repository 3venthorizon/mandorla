package com.devlambda.mandorla.core.command;

import com.devlambda.mandorla.core.panel.Workspace;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;

/// Something the user can trigger, from a key, the toolbar or (later) the command palette.
/// `icon` is a key into the UI's icon set, so the command stays free of any toolkit.
public record Command(String id, String label, String icon, List<KeyChord> keys, Predicate<Workspace> enabled,
      Consumer<Workspace> action) {

   private static final Predicate<Workspace> NEVER = w -> false;
   private static final Consumer<Workspace> NOTHING = w -> { };

   public Command {
      keys = List.copyOf(keys);
   }

   /// A command that is shown (toolbar, keymap) but has no implementation yet.
   public static Command planned(String id, String label, String icon, List<KeyChord> keys) {
      return new Command(id, label, icon, keys, NEVER, NOTHING);
   }

   /// The same command (id, label, icon, keys) with behaviour.
   public Command implemented(Predicate<Workspace> whenEnabled, Consumer<Workspace> newAction) {
      return new Command(id, label, icon, keys, whenEnabled, newAction);
   }

   public boolean isEnabled(Workspace workspace) {
      return enabled.test(workspace);
   }

   /// Runs the action if the command is enabled; returns whether it ran.
   public boolean run(Workspace workspace) {
      if (!isEnabled(workspace)) {
         return false;
      }
      action.accept(workspace);
      return true;
   }

   public String tooltip() {
      return keys.isEmpty() ? label : label + "   " + keys.getFirst().display();
   }
}
