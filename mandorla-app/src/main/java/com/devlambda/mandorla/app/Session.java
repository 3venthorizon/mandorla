package com.devlambda.mandorla.app;

import com.devlambda.mandorla.core.palette.CommandItems;
import com.devlambda.mandorla.core.panel.PanelModel;
import com.devlambda.mandorla.core.panel.Places;
import com.devlambda.mandorla.core.panel.Side;
import com.devlambda.mandorla.core.panel.Workspace;
import com.devlambda.mandorla.core.server.ServerCommands;
import com.devlambda.mandorla.core.settings.Preferences;
import com.devlambda.mandorla.core.settings.Settings;
import com.devlambda.mandorla.core.settings.SettingsStore;
import com.devlambda.mandorla.ui.view.MainView;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.geometry.Rectangle2D;
import javafx.scene.layout.Region;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.util.Duration;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.concurrent.Executor;

/// Puts the app back as it was left, and keeps the settings up to date while it runs.
final class Session {

   private static final System.Logger LOG = System.getLogger(Session.class.getName());
   private static final Duration SAVE_INTERVAL = Duration.seconds(3);
   /// How much of the title bar has to be on a screen for the window to be reachable.
   private static final double GRIP_WIDTH = 120;
   private static final double GRIP_HEIGHT = 30;

   private final SettingsStore store;
   private final Workspace workspace;
   private final MainView view;
   private final CommandItems commands;
   private final Places places;
   private final Preferences preferences;
   private final ServerCommands servers;
   private final Stage stage;
   private final Executor io;
   private final Executor ui;
   private final Timeline saving = new Timeline(new KeyFrame(SAVE_INTERVAL, e -> saveIfChanged()));
   private Settings saved;
   private Optional<Settings.Window> window;

   Session(SettingsStore store, Workspace workspace, MainView view, CommandItems commands, Places places,
         Preferences preferences, ServerCommands servers, Stage stage, Executor io, Executor ui) {
      this.store = store;
      this.workspace = workspace;
      this.view = view;
      this.commands = commands;
      this.places = places;
      this.preferences = preferences;
      this.servers = servers;
      this.stage = stage;
      this.io = io;
      this.ui = ui;
      saved = store.load();
      commands.setRecent(saved.recentCommands());
      places.setFavourites(saved.favourites());
      places.setRecent(saved.recentFolders());
      preferences.setTheme(saved.theme());
      preferences.setEditor(saved.editor());
      preferences.setCheckUpdates(saved.checkUpdates());
      preferences.setCharts(saved.charts());
      servers.setKnown(saved.servers());
      servers.setKeyFiles(saved.keyFiles());
      window = saved.window().filter(Session::reachable);
   }

   Settings settings() {
      return saved;
   }

   /// Shows the stage where it was.
   void showStage() {
      window.ifPresent(this::place);
      stage.show();
      rememberBounds();
      Region root = (Region) view.node();
      stage.setMinWidth(root.minWidth(-1) + stage.getWidth() - stage.getScene().getWidth());
      stage.setMinHeight(root.minHeight(-1) + stage.getHeight() - stage.getScene().getHeight());
   }

   /// `folder` takes precedence over the remembered one.
   void restorePanel(Side side, Optional<Path> folder) {
      Settings.Panel panel = saved.panel(side);
      PanelModel model = workspace.panel(side);
      view.setTreeWidth(side, panel.treeWidth());
      model.setSort(panel.sort());
      model.setShowHidden(panel.showHidden());
      model.setGrouping(panel.grouping());
      Path home = Path.of(System.getProperty("user.home"));
      if (folder.isPresent()) {
         model.navigate(folder.get());
      } else {
         // In the background, because asking for a folder on an unreachable network drive can take long.
         io.execute(() -> navigate(model, existing(panel.folder().orElse(home), home)));
      }
   }

   /// To be called once everything is restored.
   void keepSaving() {
      saving.setCycleCount(Animation.INDEFINITE);
      saving.play();
   }

   /// Saves nothing if the app failed to start: that would replace good settings with half-restored ones.
   void close() {
      if (saving.getStatus() == Animation.Status.RUNNING) {
         saving.stop();
         save(capture());
      }
   }

   private void navigate(PanelModel model, Path folder) {
      ui.execute(() -> navigateUnlessMoved(model, folder));
   }

   private static void navigateUnlessMoved(PanelModel model, Path folder) {
      if (model.location() == null) model.navigate(folder);
   }

   private static Path existing(Path folder, Path home) {
      for (Path p = folder; p != null; p = p.getParent()) {
         if (Files.isDirectory(p)) return p;
      }
      return home;
   }

   private void saveIfChanged() {
      Settings now = capture();
      if (!now.equals(saved)) {
         saved = now;
         io.execute(() -> save(now));
      }
   }

   private void save(Settings settings) {
      try {
         store.save(settings);
      } catch (IOException e) {
         LOG.log(System.Logger.Level.WARNING, "Settings not saved", e);
      }
   }

   private void rememberBounds() {
      if (!stage.isMaximized() && !stage.isIconified() && !stage.isFullScreen()) {
         window = Optional.of(new Settings.Window(stage.getX(), stage.getY(), stage.getWidth(), stage.getHeight(),
               false));
      }
   }

   private Settings capture() {
      rememberBounds();
      Optional<Settings.Window> bounds = window.map(w -> new Settings.Window(w.x(), w.y(), w.width(), w.height(),
            stage.isMaximized()));
      return new Settings(capture(Side.LEFT), capture(Side.RIGHT), workspace.activeSide(), bounds,
            commands.recent(), places.favourites(), places.recent(), preferences.editor(), preferences.theme(),
            servers.known(), servers.keyFiles(), preferences.checkUpdates(), preferences.charts());
   }

   private Settings.Panel capture(Side side) {
      PanelModel model = workspace.panel(side);
      // A folder on a server is not one here, even if it has the same path. In an archive, the folder that holds it.
      Optional<Path> folder = model.localFolder().or(() -> saved.panel(side).folder());
      return new Settings.Panel(folder, model.sort(), model.showHidden(), view.treeWidth(side), model.grouping());
   }

   private void place(Settings.Window w) {
      Rectangle2D screen = Screen.getScreensForRectangle(w.x(), w.y(), w.width(), w.height()).getFirst()
            .getVisualBounds();
      stage.setX(w.x());
      stage.setY(w.y());
      stage.setWidth(Math.min(w.width(), screen.getWidth()));
      stage.setHeight(Math.min(w.height(), screen.getHeight()));
      stage.setMaximized(w.maximized());
   }

   /// False for a window on a monitor that is no longer there.
   private static boolean reachable(Settings.Window w) {
      double middle = w.x() + (w.width() - GRIP_WIDTH) / 2;
      return Screen.getScreens().stream()
            .anyMatch(s -> s.getVisualBounds().intersects(middle, w.y(), GRIP_WIDTH, GRIP_HEIGHT)
                  && w.y() >= s.getVisualBounds().getMinY() - GRIP_HEIGHT);
   }
}
