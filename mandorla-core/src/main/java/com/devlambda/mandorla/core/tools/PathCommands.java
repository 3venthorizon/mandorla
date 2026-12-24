package com.devlambda.mandorla.core.tools;

import com.devlambda.mandorla.core.command.CommandRegistry;
import com.devlambda.mandorla.core.command.DefaultCommands;
import com.devlambda.mandorla.core.fs.FileEntry;
import com.devlambda.mandorla.core.panel.PanelModel;
import com.devlambda.mandorla.core.panel.Side;
import com.devlambda.mandorla.core.panel.Workspace;

import java.nio.file.Path;
import java.util.List;
import java.util.stream.Collectors;

/// Copies paths as text. On a server they are the server's own paths, as a terminal there would take them.
public final class PathCommands {

   private PathCommands() {
   }

   public static void install(CommandRegistry registry, Clipboard clipboard) {
      registry.register(registry.find(DefaultCommands.COPY_PATH).orElseThrow()
            .implemented(w -> !entries(w.active()).isEmpty(), w -> copyPaths(w, clipboard)));
      registry.register(registry.find(DefaultCommands.COPY_FOLDER_PATH).orElseThrow()
            .implemented(w -> w.active().location() != null,
                  w -> copyFolder(w.activeSide(), w.active(), clipboard)));
   }

   public static void copyFolder(Side side, PanelModel panel, Clipboard clipboard) {
      Path folder = panel.location();
      if (folder != null) clipboard.copy(side, folder.toString());
   }

   private static void copyPaths(Workspace workspace, Clipboard clipboard) {
      List<FileEntry> entries = entries(workspace.active());
      if (entries.isEmpty()) return;
      String text = entries.stream()
            .map(e -> e.path().toString())
            .collect(Collectors.joining(System.lineSeparator()));
      clipboard.copy(workspace.activeSide(), text);
   }

   /// The marked entries, or else the one under the cursor.
   private static List<FileEntry> entries(PanelModel panel) {
      List<FileEntry> marked = panel.markedEntries();
      if (!marked.isEmpty()) return marked;
      return panel.cursorEntry().stream()
            .toList();
   }
}
