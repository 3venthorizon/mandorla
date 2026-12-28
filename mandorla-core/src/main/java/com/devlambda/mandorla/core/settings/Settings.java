package com.devlambda.mandorla.core.settings;

import com.devlambda.mandorla.core.panel.Grouping;
import com.devlambda.mandorla.core.panel.Side;
import com.devlambda.mandorla.core.panel.Sort;
import com.devlambda.mandorla.core.server.Server;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/// What the app remembers between runs. `recentCommands` are ids; they, the recent folders and the servers come
/// latest first.
/// `editor` is a program, or empty to let the app find one. `checkUpdates`: whether to ask GitHub for a newer version
/// at start. `keyFiles` are those chosen for some of the servers.
/// `charts` are the ids of the statistics in the order the user put them; empty for the first order.
public record Settings(Panel left, Panel right, Side active, Optional<Window> window,
      List<String> recentCommands, List<Path> favourites, List<Path> recentFolders,
      Optional<Path> editor, Theme theme, List<Server> servers, Map<Server, Path> keyFiles, boolean checkUpdates,
      List<String> charts) {

   public static final double DEFAULT_TREE_WIDTH = 212;
   public static final Settings DEFAULT = new Settings(Panel.DEFAULT, Panel.DEFAULT, Side.LEFT, Optional.empty(),
         List.of(), List.of(), List.of(), Optional.empty(), Theme.SYSTEM, List.of(), Map.of(), true,
         List.of());

   public Panel panel(Side side) {
      return side == Side.LEFT ? left : right;
   }

   public enum Theme { SYSTEM, LIGHT, DARK }

   public record Panel(Optional<Path> folder, Sort sort, boolean showHidden, double treeWidth, Grouping grouping) {

      public static final Panel DEFAULT = new Panel(Optional.empty(), Sort.DEFAULT, false, DEFAULT_TREE_WIDTH,
            Grouping.NONE);
   }

   /// The bounds are those of the window when it is not maximized.
   public record Window(double x, double y, double width, double height, boolean maximized) {
   }
}
