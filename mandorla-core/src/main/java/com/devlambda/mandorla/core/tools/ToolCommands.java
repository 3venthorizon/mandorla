package com.devlambda.mandorla.core.tools;

import com.devlambda.mandorla.core.command.CommandRegistry;
import com.devlambda.mandorla.core.command.DefaultCommands;
import com.devlambda.mandorla.core.fs.FileEntry;
import com.devlambda.mandorla.core.fs.FileOpener;
import com.devlambda.mandorla.core.operation.Prompts;
import com.devlambda.mandorla.core.panel.PanelModel;
import com.devlambda.mandorla.core.panel.Side;
import com.devlambda.mandorla.core.panel.Workspace;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.Executor;

/// Connects the commands that start other programs. Starting one can take a moment, so it happens on `io`.
public final class ToolCommands {

   private static final int MOST_FILES = 20;

   private final Tools tools;
   private final Prompts prompts;
   private final Executor io;
   private final Executor ui;

   private ToolCommands(Tools tools, Prompts prompts, Executor io, Executor ui) {
      this.tools = tools;
      this.prompts = prompts;
      this.io = io;
      this.ui = ui;
   }

   public static void install(CommandRegistry registry, Tools tools, Prompts prompts, Executor io, Executor ui) {
      ToolCommands commands = new ToolCommands(tools, prompts, io, ui);
      registry.register(registry.find(DefaultCommands.EDIT).orElseThrow()
            .implemented(w -> !w.active().remote() && !files(w.active()).isEmpty(), commands::edit));
      registry.register(registry.find(DefaultCommands.TERMINAL).orElseThrow()
            .implemented(ToolCommands::hasLocalFolder, commands::terminal));
   }

   /// Opens files of the active panel, and says there when that fails.
   public static FileOpener opener(Workspace workspace, Tools tools, Prompts prompts, Executor io, Executor ui) {
      ToolCommands commands = new ToolCommands(tools, prompts, io, ui);
      return file -> commands.open(workspace, file);
   }

   private static boolean hasLocalFolder(Workspace workspace) {
      PanelModel panel = workspace.active();
      return panel.location() != null && panel.error().isEmpty() && !panel.remote();
   }

   private void open(Workspace workspace, Path file) {
      if (workspace.active().remote()) {
         prompts.notice(workspace.activeSide(), "Files on a server cannot be opened",
               "Look at it with F3, or copy it to this computer first");
         return;
      }
      start(workspace.activeSide(), "Could not be opened", () -> tools.open(file));
   }

   private void edit(Workspace workspace) {
      Side side = workspace.activeSide();
      List<Path> files = files(workspace.active());
      if (files.size() > MOST_FILES) {
         prompts.notice(side, "Too many files", files.size() + " are marked; at most " + MOST_FILES
               + " can be edited at once");
         return;
      }
      start(side, "The editor did not start", () -> tools.edit(files));
   }

   private void terminal(Workspace workspace) {
      Path folder = workspace.active().location();
      start(workspace.activeSide(), "The terminal did not start", () -> tools.openTerminal(folder));
   }

   private void start(Side side, String failure, Start program) {
      io.execute(() -> attempt(side, failure, program));
   }

   private void attempt(Side side, String failure, Start program) {
      try {
         program.run();
      } catch (IOException e) {
         ui.execute(() -> prompts.notice(side, failure, String.valueOf(e.getMessage())));
      }
   }

   /// Folders among the marked entries are passed over.
   private static List<Path> files(PanelModel panel) {
      return panel.selection().stream().filter(e -> !e.directory()).map(FileEntry::path).toList();
   }

   @FunctionalInterface
   private interface Start {

      void run() throws IOException;
   }
}
