package com.devlambda.mandorla.app;

import com.devlambda.mandorla.core.command.Command;
import com.devlambda.mandorla.core.command.CommandRegistry;
import com.devlambda.mandorla.core.command.DefaultCommands;
import com.devlambda.mandorla.core.fs.FileSources;
import com.devlambda.mandorla.core.fs.NioAttributeEditor;
import com.devlambda.mandorla.core.fs.NioFileSource;
import com.devlambda.mandorla.core.operation.CompareCommand;
import com.devlambda.mandorla.core.operation.LocalTrash;
import com.devlambda.mandorla.core.operation.OperationCommands;
import com.devlambda.mandorla.core.operation.OperationService;
import com.devlambda.mandorla.core.operation.Trash;
import com.devlambda.mandorla.core.palette.CommandItems;
import com.devlambda.mandorla.core.palette.FileItems;
import com.devlambda.mandorla.core.palette.FolderItems;
import com.devlambda.mandorla.core.palette.Palette;
import com.devlambda.mandorla.core.palette.ServerItems;
import com.devlambda.mandorla.core.panel.PanelModel;
import com.devlambda.mandorla.core.panel.Places;
import com.devlambda.mandorla.core.panel.Side;
import com.devlambda.mandorla.core.panel.Workspace;
import com.devlambda.mandorla.core.preview.FilePreviewer;
import com.devlambda.mandorla.core.properties.NioPropertyReader;
import com.devlambda.mandorla.core.server.ServerCommands;
import com.devlambda.mandorla.core.settings.Preferences;
import com.devlambda.mandorla.core.settings.PropertiesStore;
import com.devlambda.mandorla.core.settings.SettingsStore;
import com.devlambda.mandorla.core.tools.PathCommands;
import com.devlambda.mandorla.core.tools.ToolCommands;
import com.devlambda.mandorla.sftp.SftpServers;
import com.devlambda.mandorla.ui.SystemClipboard;
import com.devlambda.mandorla.ui.Theme;
import com.devlambda.mandorla.ui.WindowFrame;
import com.devlambda.mandorla.ui.icon.IconSet;
import com.devlambda.mandorla.ui.icon.LineIcons;
import com.devlambda.mandorla.ui.view.AboutView;
import com.devlambda.mandorla.ui.view.InlinePrompts;
import com.devlambda.mandorla.ui.view.MainView;
import com.devlambda.mandorla.ui.view.OperationsView;
import com.devlambda.mandorla.ui.view.ServerCards;
import com.devlambda.mandorla.ui.view.SettingsView;
import com.devlambda.mandorla.ui.view.TopBar;
import javafx.animation.PauseTransition;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.image.Image;
import javafx.scene.input.KeyCombination;
import javafx.stage.Stage;
import javafx.util.Duration;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/// The composition root: the only place that chooses implementations.
///
/// Options: `--left=DIR`, `--right=DIR`, `--active=left|right`, `--theme=light|dark` (default: what the user chose),
/// `--keys=F7,=name,ENTER`, which presses keys (and types what follows `=`) once both panels have loaded,
/// `--snapshot=FILE.png`, which then renders the window, saves it and exits, `--settings=FILE`, and
/// `--ssh=DIR`, the folder with the keys and known servers in place of the user's `.ssh`.
/// Runs with `--keys` or `--snapshot` neither read nor change the user's settings unless `--settings` is given.
public final class Main extends Application {

   private final ExecutorService io = Executors.newVirtualThreadPerTaskExecutor();
   private Session session;
   private SftpServers servers;

   @Override
   public void start(Stage stage) {
      Map<String, String> options = getParameters().getNamed();
      FileSources source = new FileSources(new NioFileSource());
      PanelModel left = new PanelModel(source, io, this::onUiThread);
      PanelModel right = new PanelModel(source, io, this::onUiThread);
      Workspace workspace = new Workspace(left, right);
      IconSet icons = new LineIcons();
      InlinePrompts prompts = new InlinePrompts(icons);
      Preferences preferences = new Preferences();
      DesktopTools tools = new DesktopTools(preferences::editor);
      CommandRegistry registry = DefaultCommands.create(
            ToolCommands.opener(workspace, tools, prompts, io, this::onUiThread));
      OperationService operations = new OperationService(io, this::onUiThread,
            new LocalTrash(trash(), source::remote), new NioAttributeEditor(), prompts);
      OperationCommands.install(registry, operations, prompts, workspace);
      CompareCommand.install(registry, workspace, prompts);
      ToolCommands.install(registry, tools, prompts, io, this::onUiThread);
      SystemClipboard clipboard = new SystemClipboard();
      PathCommands.install(registry, clipboard);
      Path home = Path.of(System.getProperty("user.home"));
      servers = new SftpServers(Path.of(options.getOrDefault("ssh", home.resolve(".ssh").toString())));
      ServerCommands serverCommands = new ServerCommands(servers, source, workspace, new ServerCards(prompts, icons),
            prompts, home, io, this::onUiThread);
      serverCommands.install(registry, () -> operations.running().isEmpty());
      CommandItems commands = new CommandItems(registry, workspace);
      Places places = new Places(workspace);
      DefaultCommands.install(registry, places);
      Palette palette = new Palette(List.of(FolderItems.favourites(places, workspace),
            new ServerItems(serverCommands), commands,
            FolderItems.recent(places, workspace), new FileItems(workspace)));
      SettingsView settings = new SettingsView(registry, workspace, preferences, tools::automaticEditor, icons, io,
            this::onUiThread);
      // Set by the installed app's launcher.
      String version = System.getProperty("jpackage.app-version");
      AboutView about = new AboutView(registry, version == null ? "Built from source" : "Version " + version,
            getHostServices()::showDocument, icons);
      MainView view = new MainView(workspace, registry, icons, palette, places, new FilePreviewer(source),
            new NioPropertyReader(), operations::start, prompts, new OperationsView(operations, icons), settings,
            about, clipboard, io, this::onUiThread);

      Scene scene = new Scene((Parent) view.node(), 1440, 900);
      session = new Session(store(options), workspace, view, commands, places, preferences, serverCommands,
            stage, io, this::onUiThread);
      Theme.follow(preferences, scene);
      if (options.containsKey("theme")) {
         // Only shown, as the user's own choice is what gets saved.
         Theme.valueOf(options.get("theme").toUpperCase(Locale.ROOT)).apply(scene);
      }
      view.install(scene);
      WindowFrame.extend(stage, scene, TopBar.HEIGHT);
      stage.setTitle("Mandorla Commander");
      List.of(16, 32, 48, 256).forEach(size -> stage.getIcons().add(icon(size)));
      stage.setScene(scene);
      fullScreen(registry, stage);

      session.showStage();
      session.restorePanel(Side.LEFT, folder(options, "left"));
      session.restorePanel(Side.RIGHT, folder(options, "right"));
      String active = options.getOrDefault("active", session.settings().active().name());
      workspace.activate(Side.valueOf(active.toUpperCase(Locale.ROOT)));
      view.focusActive();
      session.keepSaving();

      String snapshot = options.get("snapshot");
      Runnable finish = snapshot == null ? () -> { } : () -> snapshot(scene, Path.of(snapshot));
      if (snapshot != null || options.containsKey("keys")) {
         PauseTransition wait = new PauseTransition(Duration.seconds(2));
         wait.setOnFinished(e -> new KeyScript(scene, options.getOrDefault("keys", "")).play(finish));
         wait.play();
      }
   }

   /// Waits briefly, because an interrupted copy still has to remove its partial file.
   @Override
   public void stop() throws InterruptedException {
      io.shutdownNow();
      io.awaitTermination(3, TimeUnit.SECONDS);
      if (session != null) session.close();
      if (servers != null) servers.close();
   }

   /// Results that arrive while the app is closing are dropped: handling them could start new work.
   private void onUiThread(Runnable task) {
      Platform.runLater(() -> runUnlessClosing(task));
   }

   private void runUnlessClosing(Runnable task) {
      if (!io.isShutdown()) task.run();
   }

   /// Escape is not the way out, as it already unmarks files.
   private static void fullScreen(CommandRegistry registry, Stage stage) {
      Command command = registry.find(DefaultCommands.FULL_SCREEN).orElseThrow();
      registry.register(command.implemented(w -> true, w -> stage.setFullScreen(!stage.isFullScreen())));
      stage.setFullScreenExitKeyCombination(KeyCombination.NO_MATCH);
      stage.setFullScreenExitHint("Press F11 to leave full screen");
   }

   private static Image icon(int size) {
      return new Image(Main.class.getResource("icon/" + size + ".png").toExternalForm());
   }

   private static Optional<Path> folder(Map<String, String> options, String name) {
      return Optional.ofNullable(options.get(name)).map(f -> Path.of(f).toAbsolutePath());
   }

   private static SettingsStore store(Map<String, String> options) {
      if (options.containsKey("settings")) return new PropertiesStore(Path.of(options.get("settings")));
      boolean scripted = options.containsKey("snapshot") || options.containsKey("keys");
      return scripted ? SettingsStore.NONE : new PropertiesStore(settingsFolder().resolve("settings.properties"));
   }

   private static Trash trash() {
      return System.getProperty("os.name").equals("Linux") ? new GioTrash() : new DesktopTrash();
   }

   private static Path settingsFolder() {
      Path home = Path.of(System.getProperty("user.home"));
      String os = System.getProperty("os.name");
      if (os.startsWith("Windows")) {
         return environmentFolder("APPDATA", home.resolve("AppData/Roaming")).resolve("Mandorla");
      }
      return os.startsWith("Mac") ? home.resolve("Library/Application Support/Mandorla")
            : environmentFolder("XDG_CONFIG_HOME", home.resolve(".config")).resolve("mandorla");
   }

   private static Path environmentFolder(String variable, Path fallback) {
      return Optional.ofNullable(System.getenv(variable)).filter(v -> !v.isBlank()).map(Path::of).orElse(fallback);
   }

   private static void snapshot(Scene scene, Path file) {
      try {
         PngWriter.write(scene.snapshot(null), file);
      } catch (IOException e) {
         throw new UncheckedIOException(e);
      } finally {
         Platform.exit();
      }
   }
}
