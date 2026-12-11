package com.devlambda.mandorla.core.command;

import java.nio.file.Path;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;

import com.devlambda.mandorla.core.fs.FsEntry;
import com.devlambda.mandorla.core.fs.NamePattern;
import com.devlambda.mandorla.core.panel.PanelState;
import com.devlambda.mandorla.core.panel.Workspace;

/**
 * The navigation and selection commands of the two panels.
 */
public final class PanelCommands {

   private PanelCommands() {
   }

   /**
    * Registers the panel commands, all acting on the active panel of {@code workspace}.
    *
    * @param opener opens a file that is not a directory (the application passes the OS default handler)
    * @param patternPrompt asks the user for a name pattern, given a title; empty if the user cancels
    */
   public static void register(CommandRegistry registry, Workspace workspace, Consumer<Path> opener,
         Function<String, Optional<String>> patternPrompt) {
      registerNavigation(registry, workspace, opener);
      registerMarking(registry, workspace, patternPrompt);
   }

   private static void registerNavigation(CommandRegistry registry, Workspace workspace, Consumer<Path> opener) {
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

   private static void registerMarking(CommandRegistry registry, Workspace workspace,
         Function<String, Optional<String>> patternPrompt) {
      registry.register(Command.of("panel.mark-toggle", "Mark and move down",
            () -> workspace.active().toggleMarkAtCursorAndAdvance(), "Insert", "Space"));
      registry.register(Command.of("panel.mark-all", "Mark all", () -> workspace.active().markAll(), "Mod+A"));
      registry.register(Command.of("panel.mark-clear", "Clear marks", () -> workspace.active().clearMarks(),
            "Mod+Shift+A"));
      registry.register(Command.of("panel.mark-invert", "Invert marked files", () -> workspace.active().invertMarks(),
            "Multiply", "Shift+Digit8"));
      registry.register(Command.of("panel.mark-pattern", "Mark files by pattern",
            () -> markByPattern(workspace.active(), patternPrompt, true), "Add", "Plus", "Shift+Equals"));
      registry.register(Command.of("panel.unmark-pattern", "Unmark files by pattern",
            () -> markByPattern(workspace.active(), patternPrompt, false), "Subtract", "Minus"));
   }

   private static void markByPattern(PanelState panel, Function<String, Optional<String>> prompt, boolean mark) {
      String title = mark ? "Mark files" : "Unmark files";

      prompt.apply(title).map(NamePattern::parse).filter(pattern -> !pattern.isEmpty())
            .ifPresent(pattern -> applyPattern(panel, pattern, mark));
   }

   private static void applyPattern(PanelState panel, NamePattern pattern, boolean mark) {
      if (mark) {
         panel.markMatching(pattern);
      } else {
         panel.unmarkMatching(pattern);
      }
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
