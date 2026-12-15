package com.devlambda.mandorla.core.settings;

import com.devlambda.mandorla.core.panel.Side;
import com.devlambda.mandorla.core.panel.Sort;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

/// What the app remembers between runs. `recentCommands` are ids; the recent ones come latest first.
/// `editor` is a program; there is no way yet to choose one other than in the settings file.
public record Settings(Panel left, Panel right, Side active, Optional<Window> window,
      List<String> recentCommands, List<Path> favourites, List<Path> recentFolders,
      Optional<Path> editor) {

   public static final double DEFAULT_TREE_WIDTH = 212;
   public static final Settings DEFAULT = new Settings(Panel.DEFAULT, Panel.DEFAULT, Side.LEFT, Optional.empty(),
         List.of(), List.of(), List.of(), Optional.empty());

   public Panel panel(Side side) {
      return side == Side.LEFT ? left : right;
   }

   public record Panel(Optional<Path> folder, Sort sort, boolean showHidden, double treeWidth) {

      public static final Panel DEFAULT = new Panel(Optional.empty(), Sort.DEFAULT, false, DEFAULT_TREE_WIDTH);
   }

   /// The bounds are those of the window when it is not maximized.
   public record Window(double x, double y, double width, double height, boolean maximized) {
   }
}
