package com.devlambda.mandorla.core.palette;

import com.devlambda.mandorla.core.command.Command;
import com.devlambda.mandorla.core.command.CommandRegistry;
import com.devlambda.mandorla.core.command.DefaultCommands;
import com.devlambda.mandorla.core.panel.Workspace;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/// The commands that can run right now, those last used from the palette first.
public final class CommandItems implements PaletteSource {

   private static final int MOST_RECENT = 5;

   private final CommandRegistry registry;
   private final Workspace workspace;
   private List<String> recent = List.of();

   public CommandItems(CommandRegistry registry, Workspace workspace) {
      this.registry = registry;
      this.workspace = workspace;
   }

   /// Ids, the latest first.
   public List<String> recent() {
      return recent;
   }

   public void setRecent(List<String> ids) {
      recent = ids.stream()
            .distinct()
            .limit(MOST_RECENT)
            .toList();
   }

   @Override
   public List<PaletteItem> items() {
      Set<Command> commands = new LinkedHashSet<>();
      recent.stream()
            .map(registry::find)
            .flatMap(Optional::stream)
            .forEach(commands::add);
      commands.addAll(registry.all());
      return commands.stream()
            .filter(c -> !c.id().equals(DefaultCommands.PALETTE) && c.isEnabled(workspace))
            .map(this::item)
            .toList();
   }

   @Override
   public List<PaletteItem> suggestions() {
      return items();
   }

   private PaletteItem item(Command command) {
      String shortcut = command.keys().isEmpty() ? "" : command.keys().getFirst().display();
      return new PaletteItem(command.label(), command.icon(), shortcut, () -> run(command));
   }

   private void run(Command command) {
      if (command.run(workspace)) {
         List<String> ids = new ArrayList<>(recent);
         ids.addFirst(command.id());
         setRecent(ids);
      }
   }
}
