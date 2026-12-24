package com.devlambda.mandorla.core.command;

import com.devlambda.mandorla.core.fs.FileEntry;
import com.devlambda.mandorla.core.fs.FileOpener;
import com.devlambda.mandorla.core.panel.Grouping;
import com.devlambda.mandorla.core.panel.PanelModel;
import com.devlambda.mandorla.core.panel.Places;
import com.devlambda.mandorla.core.panel.Workspace;

import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;

public final class DefaultCommands {

   public static final String SWITCH_PANEL = "panel.switch";
   public static final String OPEN = "panel.open";
   public static final String LOOK_INSIDE = "panel.lookInside";
   public static final String OPEN_WITH_PROGRAM = "file.openWithProgram";
   public static final String UP = "panel.up";
   public static final String BACK = "panel.back";
   public static final String FORWARD = "panel.forward";
   public static final String REFRESH = "panel.refresh";
   public static final String GO_TO = "panel.goTo";
   public static final String FAVOURITE = "panel.favourite";
   public static final String TOGGLE_HIDDEN = "panel.hidden";
   public static final String GROUP = "panel.group";
   public static final String GROUP_BY_TYPE = "panel.groupByType";
   public static final String GROUP_BY_SIZE = "panel.groupBySize";
   public static final String GROUP_BY_MODIFIED = "panel.groupByModified";
   public static final String UNGROUP = "panel.ungroup";
   public static final String MARK = "mark.toggle";
   public static final String MARK_ALL = "mark.all";
   public static final String MARK_NONE = "mark.none";
   public static final String MARK_INVERT = "mark.invert";
   public static final String MARK_UP = "mark.up";
   public static final String MARK_DOWN = "mark.down";
   public static final String MARK_TO_START = "mark.toStart";
   public static final String MARK_TO_END = "mark.toEnd";
   public static final String SWAP = "workspace.swap";
   public static final String MIRROR = "workspace.mirror";
   public static final String COPY = "file.copy";
   public static final String MOVE = "file.move";
   public static final String NEW_FOLDER = "file.newFolder";
   public static final String RENAME = "file.rename";
   public static final String DELETE = "file.delete";
   public static final String PERMISSIONS = "file.permissions";
   public static final String UNDO = "file.undo";
   public static final String VIEW = "file.view";
   public static final String PROPERTIES = "file.properties";
   public static final String STATISTICS = "panel.statistics";
   public static final String CLEAR_FILTER = "panel.clearFilter";
   public static final String OPEN_FOLDER_OF = "panel.openFolderOf";
   public static final String EDIT = "file.edit";
   public static final String COMPARE = "workspace.compare";
   public static final String TERMINAL = "shell.terminal";
   public static final String CONNECT = "server.connect";
   public static final String DISCONNECT = "server.disconnect";
   public static final String PALETTE = "app.palette";
   public static final String SETTINGS = "app.settings";
   public static final String ABOUT = "app.about";
   public static final String CHECK_UPDATES = "app.updates";
   public static final String FULL_SCREEN = "app.fullscreen";
   public static final String COPY_PATH = "file.copyPath";
   public static final String COPY_FOLDER_PATH = "panel.copyPath";

   private static final Predicate<Workspace> ALWAYS = w -> true;

   private DefaultCommands() {
   }

   public static CommandRegistry create(FileOpener opener) {
      CommandRegistry registry = new CommandRegistry();
      Consumer<Workspace> open = w -> open(w.active(), opener);
      registry.register(command(SWITCH_PANEL, "Switch panel", "swap", Workspace::switchActive, "TAB", "Shift+TAB"));
      registry.register(command(OPEN, "Open", "folder", open, "ENTER"));
      registry.register(Command.planned(LOOK_INSIDE, "Look inside as an archive", "file-archive",
            keys("Mod+PAGE_DOWN")));
      registry.register(Command.planned(OPEN_WITH_PROGRAM, "Open with its program", "file", keys("Shift+ENTER")));
      registry.register(command(UP, "Up one folder", "arrowUp", w -> w.active().up(), "BACK_SPACE"));
      registry.register(new Command(BACK, "Back", "arrowLeft", keys("Alt+LEFT"), w -> w.active().canGoBack(),
            w -> w.active().back()));
      registry.register(new Command(FORWARD, "Forward", "arrowRight", keys("Alt+RIGHT"),
            w -> w.active().canGoForward(), w -> w.active().forward()));
      registry.register(command(REFRESH, "Refresh", "refresh", w -> w.active().refresh(), "Mod+R"));
      registry.register(Command.planned(GO_TO, "Go to folder", "folder", keys("Mod+L")));
      registry.register(Command.planned(FAVOURITE, "Add or remove favourite", "star", keys("Mod+D")));
      registry.register(command(TOGGLE_HIDDEN, "Show hidden files", "eye", DefaultCommands::toggleHidden,
            "Mod+PERIOD"));
      registry.register(command(GROUP, "Next grouping", "groups",
            w -> w.active().setGrouping(w.active().grouping().next()), "Mod+G"));
      registry.register(grouping(GROUP_BY_TYPE, "Group by type", Grouping.TYPE));
      registry.register(grouping(GROUP_BY_SIZE, "Group by size", Grouping.SIZE));
      registry.register(grouping(GROUP_BY_MODIFIED, "Group by modified date", Grouping.MODIFIED));
      registry.register(grouping(UNGROUP, "No groups", Grouping.NONE));
      registry.register(command(MARK, "Mark", "check", w -> w.active().toggleMark(), "SPACE", "INSERT"));
      registry.register(command(MARK_ALL, "Mark all", "check", w -> w.active().markAll(), "Mod+A"));
      registry.register(command(MARK_NONE, "Unmark all", "close", w -> w.active().clearMarks(), "Mod+Shift+A",
            "ESCAPE"));
      registry.register(new Command(MARK_INVERT, "Invert marks", "invert", keys("Mod+I", "MULTIPLY"),
            w -> !w.active().entries().isEmpty(), w -> w.active().invertMarks()));
      registry.register(command(MARK_UP, "Mark upward", "check", w -> extendBy(w.active(), -1), "Shift+UP"));
      registry.register(command(MARK_DOWN, "Mark downward", "check", w -> extendBy(w.active(), 1), "Shift+DOWN"));
      registry.register(command(MARK_TO_START, "Mark to the start", "check", w -> w.active().extendMarks(0),
            "Shift+HOME"));
      registry.register(command(MARK_TO_END, "Mark to the end", "check",
            w -> w.active().extendMarks(w.active().entries().size() - 1), "Shift+END"));
      registry.register(command(SWAP, "Swap panels", "swap", Workspace::swapLocations, "Mod+U"));
      registry.register(command(MIRROR, "Same folder in both panels", "mirror", Workspace::mirror, "Alt+O"));
      registry.register(Command.planned(COPY, "Copy to other panel", "copy", keys("F5", "Mod+C", "Mod+V")));
      registry.register(Command.planned(MOVE, "Move to other panel", "move", keys("F6", "Mod+X")));
      registry.register(Command.planned(NEW_FOLDER, "New folder", "folderPlus", keys("F7")));
      registry.register(Command.planned(RENAME, "Rename", "rename", keys("F2", "Shift+F6")));
      registry.register(Command.planned(DELETE, "Delete", "trash", keys("F8", "Delete")));
      registry.register(Command.planned(PERMISSIONS, "Permissions", "lock", keys("Alt+ENTER")));
      registry.register(Command.planned(COPY_PATH, "Copy path", "copy", keys("Mod+Shift+C")));
      registry.register(Command.planned(COPY_FOLDER_PATH, "Copy folder path", "copy", List.of()));
      registry.register(Command.planned(UNDO, "Undo", "undo", keys("Mod+Z")));
      registry.register(Command.planned(VIEW, "View", "view", keys("F3")));
      registry.register(Command.planned(EDIT, "Edit", "edit", keys("F4")));
      registry.register(Command.planned(PROPERTIES, "Properties", "properties", keys("F9")));
      registry.register(Command.planned(STATISTICS, "Statistics", "chart", keys("F12")));
      registry.register(Command.planned(CLEAR_FILTER, "Clear the filter", "close", keys("Mod+Shift+F12")));
      registry.register(new Command(OPEN_FOLDER_OF, "Open the folder that holds it", "folder", keys("Mod+ENTER"),
            DefaultCommands::inSubfolder, w -> w.active().cursorEntry().ifPresent(e -> w.active().reveal(e.path()))));
      registry.register(Command.planned(COMPARE, "Compare folders", "compare", List.of()));
      registry.register(Command.planned(TERMINAL, "Terminal here", "terminal", keys("F10")));
      registry.register(Command.planned(CONNECT, "Connect to server", "server", keys("Mod+K")));
      registry.register(Command.planned(DISCONNECT, "Disconnect", "close", List.of()));
      registry.register(Command.planned(PALETTE, "Command palette", "search", keys("Mod+Shift+P")));
      registry.register(Command.planned(SETTINGS, "Settings", "sliders", keys("Mod+COMMA")));
      registry.register(Command.planned(ABOUT, "About Mandorla Commander", "info", keys("F1")));
      registry.register(Command.planned(CHECK_UPDATES, "Check for updates", "download", List.of()));
      registry.register(Command.planned(FULL_SCREEN, "Full screen", "screen", keys("F11")));
      return registry;
   }

   /// Implements the favourite command, which needs to know the places.
   public static void install(CommandRegistry registry, Places places) {
      Command favourite = registry.find(FAVOURITE).orElseThrow();
      registry.register(favourite.implemented(w -> w.active().local(),
            w -> places.toggleFavourite(w.active().location())));
   }

   /// Faded when the panel is already grouped that way.
   private static Command grouping(String id, String label, Grouping grouping) {
      return new Command(id, label, "groups", List.of(), w -> w.active().grouping() != grouping,
            w -> w.active().setGrouping(grouping));
   }

   private static void extendBy(PanelModel panel, int rows) {
      panel.extendMarks(panel.cursor() + rows);
   }

   private static Command command(String id, String label, String icon, Consumer<Workspace> action,
         String... keys) {
      return new Command(id, label, icon, keys(keys), ALWAYS, action);
   }

   private static List<KeyChord> keys(String... keys) {
      return Arrays.stream(keys)
            .map(KeyChord::parse)
            .toList();
   }

   private static void open(PanelModel panel, FileOpener opener) {
      panel.cursorEntry().ifPresent(entry -> openEntry(panel, entry, opener));
   }

   private static void openEntry(PanelModel panel, FileEntry entry, FileOpener opener) {
      if (entry.directory()) panel.navigate(entry.path());
      else opener.open(entry.path());
   }

   /// Whether the entry at the cursor lies below the folder, as it does while subfolders are filtered.
   private static boolean inSubfolder(Workspace workspace) {
      PanelModel panel = workspace.active();
      return panel.cursorEntry().map(e -> !e.path().getParent().equals(panel.location())).orElse(false);
   }

   private static void toggleHidden(Workspace workspace) {
      boolean show = !workspace.active().showHidden();
      workspace.active().setShowHidden(show);
      workspace.inactive().setShowHidden(show);
   }
}
