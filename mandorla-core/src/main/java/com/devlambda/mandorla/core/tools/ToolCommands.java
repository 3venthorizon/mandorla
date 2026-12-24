package com.devlambda.mandorla.core.tools;

import com.devlambda.mandorla.core.command.CommandRegistry;
import com.devlambda.mandorla.core.command.DefaultCommands;
import com.devlambda.mandorla.core.fs.Archives;
import com.devlambda.mandorla.core.fs.FileEntry;
import com.devlambda.mandorla.core.fs.FileOpener;
import com.devlambda.mandorla.core.operation.Prompts;
import com.devlambda.mandorla.core.panel.PanelModel;
import com.devlambda.mandorla.core.panel.Side;
import com.devlambda.mandorla.core.panel.Workspace;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Executor;

/// Connects the commands that start other programs. Starting one can take a moment, so it happens on `io`.
public final class ToolCommands {

   private static final int MOST_FILES = 20;

   private final Tools tools;
   private final Archives archives;
   private final Prompts prompts;
   private final Executor io;
   private final Executor ui;

   private ToolCommands(Tools tools, Archives archives, Prompts prompts, Executor io, Executor ui) {
      this.tools = tools;
      this.archives = archives;
      this.prompts = prompts;
      this.io = io;
      this.ui = ui;
   }

   public static void install(CommandRegistry registry, Tools tools, Archives archives, Prompts prompts, Executor io,
         Executor ui) {
      ToolCommands commands = new ToolCommands(tools, archives, prompts, io, ui);
      registry.register(registry.find(DefaultCommands.EDIT).orElseThrow()
            .implemented(w -> w.active().local() && !files(w.active()).isEmpty(), commands::edit));
      registry.register(registry.find(DefaultCommands.TERMINAL).orElseThrow()
            .implemented(ToolCommands::hasLocalFolder, commands::terminal));
      registry.register(registry.find(DefaultCommands.LOOK_INSIDE).orElseThrow()
            .implemented(w -> cursorFile(w).isPresent(), w -> commands.lookInside(w, cursorFile(w).orElseThrow())));
      registry.register(registry.find(DefaultCommands.OPEN_WITH_PROGRAM).orElseThrow()
            .implemented(w -> cursorFile(w).isPresent(),
                  w -> commands.openWithProgram(w, cursorFile(w).orElseThrow())));
   }

   private static Optional<Path> cursorFile(Workspace workspace) {
      return workspace.active().cursorEntry().filter(e -> !e.directory()).map(FileEntry::path);
   }

   /// Opens files of the active panel, and says there when that fails.
   public static FileOpener opener(Workspace workspace, Tools tools, Archives archives, Prompts prompts, Executor io,
         Executor ui) {
      ToolCommands commands = new ToolCommands(tools, archives, prompts, io, ui);
      return file -> commands.open(workspace, file);
   }

   private static boolean hasLocalFolder(Workspace workspace) {
      PanelModel panel = workspace.active();
      return panel.local() && panel.error().isEmpty();
   }

   /// An archive is gone into like a folder.
   private void open(Workspace workspace, Path file) {
      if (archives.opens(file)) lookInside(workspace, file);
      else openWithProgram(workspace, file);
   }

   private void lookInside(Workspace workspace, Path file) {
      Side side = workspace.activeSide();
      workspace.active().openArchive(file, reason -> prompts.notice(side, "Could not open the archive", reason));
   }

   /// A file in an archive is copied out first, as programs cannot reach it there.
   private void openWithProgram(Workspace workspace, Path file) {
      if (workspace.active().remote()) {
         prompts.notice(workspace.activeSide(), "Files on a server cannot be opened",
               "Look at it with F3, or copy it to this computer first");
         return;
      }
      boolean archived = workspace.active().archive().isPresent();
      start(workspace.activeSide(), "Could not be opened", () -> tools.open(archived ? archives.extract(file) : file));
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
      return panel.selection().stream()
            .filter(e -> !e.directory())
            .map(FileEntry::path)
            .toList();
   }

   @FunctionalInterface
   private interface Start {

      void run() throws IOException;
   }
}
