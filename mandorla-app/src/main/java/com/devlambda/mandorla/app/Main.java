package com.devlambda.mandorla.app;

import com.devlambda.mandorla.archive.CompressArchives;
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
import com.devlambda.mandorla.core.server.Passwords;
import com.devlambda.mandorla.core.server.Protocol;
import com.devlambda.mandorla.core.server.ServerCommands;
import com.devlambda.mandorla.core.server.Servers;
import com.devlambda.mandorla.core.settings.Preferences;
import com.devlambda.mandorla.core.settings.PropertiesStore;
import com.devlambda.mandorla.core.settings.SettingsStore;
import com.devlambda.mandorla.core.settings.SystemChoice;
import com.devlambda.mandorla.core.tools.PathCommands;
import com.devlambda.mandorla.core.tools.ToolCommands;
import com.devlambda.mandorla.core.update.HttpFetcher;
import com.devlambda.mandorla.core.update.Installation;
import com.devlambda.mandorla.core.update.Updates;
import com.devlambda.mandorla.core.update.Version;
import com.devlambda.mandorla.ftp.FtpServers;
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
import com.devlambda.mandorla.ui.view.UpdateNotice;
import javafx.animation.PauseTransition;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.Parent;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.image.Image;
import javafx.scene.input.KeyCombination;
import javafx.scene.layout.HBox;
import javafx.scene.paint.Color;
import javafx.stage.PopupWindow;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.util.Duration;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/// The composition root: the only place that chooses implementations.
///
/// Options: `--left=DIR`, `--right=DIR`, `--active=left|right`, `--theme=light|dark` (default: what the user chose),
/// `--keys=F7,=name,ENTER`, which presses keys (types what follows `=`, clicks at `@x:y`, drags along
/// `@x:y>x:y` and right-clicks at `!x:y`, in pixels of the window) once both panels have loaded,
/// `--snapshot=FILE.png`, which then renders the window with any menu open, saves it and exits, `--settings=FILE`, and
/// `--ssh=DIR`, the folder with the keys, known servers and certificates in place of the user's own, and
/// `--version=X`, which
/// makes the app take itself for version X, as when checking for updates.
/// A folder or file without an option, also as a `file:` URI, opens in the active panel, as when it is typed into
/// the path. Linux gives one so when the app is the default file manager.
/// Runs with `--keys` or `--snapshot` neither read nor change the user's settings unless `--settings` is given, nor
/// use saved passwords, nor check for updates at start.
public final class Main extends Application {

   /// Set by `Launcher` before JavaFX starts.
   static SingleInstance instance = SingleInstance.NONE;

   private final ExecutorService io = Executors.newVirtualThreadPerTaskExecutor();
   private Session session;
   private SftpServers servers;
   private FtpServers ftpServers;
   private CompressArchives archives;

   @Override
   public void start(Stage stage) {
      Map<String, String> options = getParameters().getNamed();
      FileSources source = new FileSources(new NioFileSource());
      Clock clock = Clock.systemDefaultZone();
      archives = new CompressArchives();
      PanelModel left = new PanelModel(source, archives, io, this::onUiThread, clock);
      PanelModel right = new PanelModel(source, archives, io, this::onUiThread, clock);
      Workspace workspace = new Workspace(left, right);
      IconSet icons = new LineIcons();
      InlinePrompts prompts = new InlinePrompts(icons);
      Preferences preferences = new Preferences();
      DesktopTools tools = new DesktopTools(preferences::editor);
      CommandRegistry registry = DefaultCommands.create(
            ToolCommands.opener(workspace, tools, archives, prompts, io, this::onUiThread));
      OperationService operations = new OperationService(io, this::onUiThread,
            new LocalTrash(trash(), source::remote), new NioAttributeEditor(), prompts);
      OperationCommands.install(registry, operations, prompts, workspace);
      CompareCommand.install(registry, workspace, prompts);
      ToolCommands.install(registry, tools, archives, prompts, io, this::onUiThread);
      SystemClipboard clipboard = new SystemClipboard();
      PathCommands.install(registry, clipboard);
      Path home = Path.of(System.getProperty("user.home"));
      Path keys = options.containsKey("ssh") ? Path.of(options.get("ssh")) : home.resolve(".ssh");
      servers = new SftpServers(keys);
      Path known = options.containsKey("ssh") ? keys : settingsFolder();
      // Before anything uses TLS, as it says there.
      ftpServers = new FtpServers(known.resolve("known_certificates"));
      Map<Protocol, Servers> byProtocol = Map.of(Protocol.SFTP, servers, Protocol.FTP, ftpServers, Protocol.FTPS,
            ftpServers);
      ServerCommands serverCommands = new ServerCommands(byProtocol, servers, passwords(options), source, workspace,
            new ServerCards(prompts, icons, keys), prompts, home, io, this::onUiThread);
      serverCommands.install(registry, () -> operations.running().isEmpty());
      CommandItems commands = new CommandItems(registry, workspace);
      Places places = new Places(workspace);
      DefaultCommands.install(registry, places);
      Palette palette = new Palette(List.of(FolderItems.favourites(places, workspace),
            new ServerItems(serverCommands), commands,
            FolderItems.recent(places, workspace), new FileItems(workspace)));
      SettingsView settings = new SettingsView(registry, workspace, preferences, tools::automaticEditor,
            systemChoices(), icons, io, this::onUiThread);
      // Set by the installed app's launcher.
      String version = options.getOrDefault("version", System.getProperty("jpackage.app-version"));
      Optional<UpdateNotice> updates = Optional.ofNullable(version).flatMap(Version::parse)
            .map(v -> new UpdateNotice(registry, updates(v), icons, getHostServices()::showDocument,
                  this::install, io, this::onUiThread));
      AboutView about = new AboutView(registry, version == null ? "Built from source" : "Version " + version,
            getHostServices()::showDocument, updates.map(u -> () -> u.check(true)), icons);
      HBox activity = new HBox(new OperationsView(operations, icons).node());
      activity.getStyleClass().add("operations");
      updates.ifPresent(u -> activity.getChildren().add(u.node()));
      MainView view = new MainView(workspace, registry, icons, palette, places, new FilePreviewer(source),
            new NioPropertyReader(), operations::start, prompts, () -> activity, settings,
            about, clipboard, preferences, clock, io, this::onUiThread);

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
      instance.onRequest(path -> Platform.runLater(() -> answer(stage, workspace, path)));
      session.restorePanel(Side.LEFT, folder(options, "left"));
      session.restorePanel(Side.RIGHT, folder(options, "right"));
      String active = options.getOrDefault("active", session.settings().active().name());
      workspace.activate(Side.valueOf(active.toUpperCase(Locale.ROOT)));
      opened(getParameters().getUnnamed()).ifPresent(p -> open(workspace, p));
      view.focusActive();
      session.keepSaving();
      if (!scripted(options) && preferences.checkUpdates()) updates.ifPresent(Main::checkSoon);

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
   public void stop() throws InterruptedException, IOException {
      io.shutdownNow();
      io.awaitTermination(3, TimeUnit.SECONDS);
      if (session != null) session.close();
      if (servers != null) servers.close();
      if (ftpServers != null) ftpServers.close();
      if (archives != null) archives.close();
      instance.close();
   }

   /// Asked by a copy started later, such as by Win+E, or by Linux to open a folder.
   private static void answer(Stage stage, Workspace workspace, Optional<String> path) {
      bringForward(stage);
      path.ifPresent(p -> open(workspace, p));
   }

   private static void bringForward(Stage stage) {
      if (stage.isIconified()) {
         stage.setIconified(false);
         // Once restored: before that, Windows does not let it come forward.
         Platform.runLater(() -> bringForward(stage));
         return;
      }
      stage.toFront();
      stage.requestFocus();
   }

   /// Results that arrive while the app is closing are dropped: handling them could start new work.
   private void onUiThread(Runnable task) {
      Platform.runLater(() -> runUnlessClosing(task));
   }

   private void runUnlessClosing(Runnable task) {
      if (!io.isShutdown()) task.run();
   }

   private static Updates updates(Version version) {
      HttpFetcher fetcher = new HttpFetcher("Mandorla-Commander/" + version);
      return new Updates(fetcher, Updates.LATEST, version, installation());
   }

   /// Only the installer leaves `app/.package` beside the launcher; the portable zip does not.
   private static Installation installation() {
      return windowsLauncher().filter(l -> Files.exists(l.resolveSibling("app").resolve(".package")))
            .map(l -> Installation.WINDOWS_INSTALLER).orElse(Installation.OTHER);
   }

   /// The path given to open, absolute, as the copy that gets it may run in another folder.
   static Optional<String> opened(List<String> arguments) {
      try {
         return arguments.stream()
               .filter(a -> !a.startsWith("--"))
               .findFirst()
               .map(a -> a.startsWith("file:") ? Path.of(URI.create(a)) : Path.of(a).toAbsolutePath())
               .map(Path::toString);
      } catch (IllegalArgumentException _) {
         return Optional.empty();
      }
   }

   /// A path that leads nowhere leaves the panel where it is, as there is nobody to tell.
   private static void open(Workspace workspace, String path) {
      Runnable opened = () -> { };
      Consumer<String> failed = _ -> { };
      workspace.active().goTo(path, opened, failed);
   }

   /// What the settings can switch on this system: Win+E and folders on Windows, the default file manager on Linux.
   private static List<SystemChoice> systemChoices() {
      List<SystemChoice> choices = new ArrayList<>();
      windowsLauncher().map(ExplorerKey::new).ifPresent(choices::add);
      if (installation() == Installation.WINDOWS_INSTALLER) {
         windowsLauncher().map(l -> new ExplorerFolders(l, ExplorerFolders.CLASSES)).ifPresent(choices::add);
      }
      DefaultFileManager.find(settingsFolder()).ifPresent(choices::add);
      return choices;
   }

   /// The program that starts this copy on Windows; built from source there is none.
   private static Optional<Path> windowsLauncher() {
      if (!System.getProperty("os.name").startsWith("Windows")) return Optional.empty();
      return Optional.ofNullable(System.getProperty("jpackage.app-path")).map(Path::of);
   }

   /// Once the window is up, so that starting is not slower for it.
   private static void checkSoon(UpdateNotice updates) {
      PauseTransition wait = new PauseTransition(Duration.seconds(3));
      wait.setOnFinished(e -> updates.check(false));
      wait.play();
   }

   /// The installer replaces the app, so the app closes; settings are saved as usual on the way.
   private void install(Path installer) throws IOException {
      new ProcessBuilder(installer.toString()).start();
      Platform.exit();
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
      if (scripted(options)) return SettingsStore.NONE;
      return new PropertiesStore(settingsFolder().resolve("settings.properties"));
   }

   private static boolean scripted(Map<String, String> options) {
      return options.containsKey("snapshot") || options.containsKey("keys");
   }

   private static Passwords passwords(Map<String, String> options) {
      if (scripted(options)) return Passwords.NONE;
      String os = System.getProperty("os.name");
      if (os.startsWith("Windows")) return new WindowsPasswords();
      return "Linux".equals(os) ? new LinuxPasswords() : Passwords.NONE;
   }

   private static Trash trash() {
      return System.getProperty("os.name").equals("Linux") ? new GioTrash() : new DesktopTrash();
   }

   static Path settingsFolder() {
      Path home = Path.of(System.getProperty("user.home"));
      String os = System.getProperty("os.name");
      if (os.startsWith("Windows")) {
         return environmentFolder("APPDATA", home.resolve("AppData/Roaming")).resolve("Mandorla");
      }
      if (os.startsWith("Mac")) return home.resolve("Library/Application Support/Mandorla");
      return environmentFolder("XDG_CONFIG_HOME", home.resolve(".config")).resolve("mandorla");
   }

   private static Path environmentFolder(String variable, Path fallback) {
      return Optional.ofNullable(System.getenv(variable)).filter(v -> !v.isBlank()).map(Path::of).orElse(fallback);
   }

   private static void snapshot(Scene scene, Path file) {
      try {
         PngWriter.write(withPopups(scene), file);
      } catch (IOException e) {
         throw new UncheckedIOException(e);
      } finally {
         Platform.exit();
      }
   }

   /// Menus open in windows of their own, which the scene's snapshot leaves out.
   private static Image withPopups(Scene scene) {
      Image window = scene.snapshot(null);
      List<PopupWindow> popups = Window.getWindows().stream()
            .filter(w -> w instanceof PopupWindow && w.isShowing())
            .map(PopupWindow.class::cast)
            .toList();
      if (popups.isEmpty()) return window;
      Canvas canvas = new Canvas(window.getWidth(), window.getHeight());
      GraphicsContext graphics = canvas.getGraphicsContext2D();
      graphics.drawImage(window, 0, 0);
      double left = scene.getWindow().getX() + scene.getX();
      double top = scene.getWindow().getY() + scene.getY();
      // The shadow round a menu is see-through.
      SnapshotParameters transparent = new SnapshotParameters();
      transparent.setFill(Color.TRANSPARENT);
      for (PopupWindow popup : popups) {
         Scene own = popup.getScene();
         Image menu = own.getRoot().snapshot(transparent, null);
         graphics.drawImage(menu, popup.getX() + own.getX() - left, popup.getY() + own.getY() - top);
      }
      return canvas.snapshot(null, null);
   }
}
