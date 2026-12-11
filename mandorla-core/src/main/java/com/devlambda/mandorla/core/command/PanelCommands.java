package com.devlambda.mandorla.core.command;

import java.nio.file.Path;
import java.util.function.Consumer;

import com.devlambda.mandorla.core.fs.FsEntry;
import com.devlambda.mandorla.core.panel.PanelState;
import com.devlambda.mandorla.core.panel.Workspace;

/**
 * The navigation commands of the two panels (M1).
 */
public final class PanelCommands {

   private PanelCommands() {
   }

   /**
    * Registers the panel commands, all acting on the active panel of {@code workspace}.
    *
    * @param opener opens a file that is not a directory (the application passes the OS default handler)
    */
   public static void register(CommandRegistry registry, Workspace workspace, Consumer<Path> opener) {
      registry.register(Command.of("panel.switch", "Switch panel", workspace::switchActive, "Tab", "Shift+Tab"));
      registry.register(Command.of("panel.open", "Open", () -> open(workspace.active(), opener), "Enter"));
      registry.register(Command.of("panel.up", "Parent folder", () -> workspace.active().goUp(), "Backspace")
            .enabledWhen(() -> workspace.active().canGoUp()));
      registry.register(Command.of("panel.back", "Back", () -> workspace.active().back(), "Alt+Left")
            .enabledWhen(() -> workspace.active().canGoBack()));
      registry.register(Command.of("panel.forward", "Forward", () -> workspace.active().forward(), "Alt+Right")
            .enabledWhen(() -> workspace.active().canGoForward()));
      registry.register(Command.of("panel.refresh", "Refresh", () -> workspace.active().refresh(), "Mod+R"));
      registry.register(Command.of("panel.toggle-hidden", "Show or hide hidden files", () -> toggleHidden(workspace),
            "Mod+Period"));
   }

   private static void open(PanelState panel, Consumer<Path> opener) {
      panel.cursorEntry().ifPresent(entry -> open(panel, entry, opener));
   }

   private static void open(PanelState panel, FsEntry entry, Consumer<Path> opener) {
      if (entry.isDirectory()) {
         panel.navigate(entry.path());
      } else {
         opener.accept(entry.path());
      }
   }

   private static void toggleHidden(Workspace workspace) {
      PanelState panel = workspace.active();
      panel.setShowHidden(!panel.showHidden());
   }
}
