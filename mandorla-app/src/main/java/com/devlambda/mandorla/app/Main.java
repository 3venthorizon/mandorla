package com.devlambda.mandorla.app;

import com.devlambda.mandorla.core.command.CommandRegistry;
import com.devlambda.mandorla.core.command.DefaultCommands;
import com.devlambda.mandorla.core.fs.FileSource;
import com.devlambda.mandorla.core.fs.NioFileSource;
import com.devlambda.mandorla.core.operation.OperationCommands;
import com.devlambda.mandorla.core.operation.OperationService;
import com.devlambda.mandorla.core.panel.PanelModel;
import com.devlambda.mandorla.core.panel.Side;
import com.devlambda.mandorla.core.panel.Workspace;
import com.devlambda.mandorla.ui.HostServicesOpener;
import com.devlambda.mandorla.ui.Theme;
import com.devlambda.mandorla.ui.icon.IconSet;
import com.devlambda.mandorla.ui.icon.LineIcons;
import com.devlambda.mandorla.ui.view.InlinePrompts;
import com.devlambda.mandorla.ui.view.MainView;
import com.devlambda.mandorla.ui.view.OperationsView;
import javafx.animation.PauseTransition;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;
import javafx.util.Duration;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/// The composition root: the only place that chooses implementations.
///
/// Options: `--left=DIR`, `--right=DIR`, `--active=left|right`, `--theme=light|dark` (default: follow the OS),
/// `--keys=F7,=name,ENTER`, which presses keys (and types what follows `=`) once both panels have loaded,
/// and `--snapshot=FILE.png`, which then renders the window, saves it and exits.
public final class Main extends Application {

   private final ExecutorService io = Executors.newVirtualThreadPerTaskExecutor();

   public static void main(String[] args) {
      launch(args);
   }

   @Override
   public void start(Stage stage) {
      Map<String, String> options = getParameters().getNamed();
      FileSource source = new NioFileSource();
      PanelModel left = new PanelModel(source, io, this::onUiThread);
      PanelModel right = new PanelModel(source, io, this::onUiThread);
      Workspace workspace = new Workspace(left, right);
      CommandRegistry registry = DefaultCommands.create(new HostServicesOpener(getHostServices()));
      IconSet icons = new LineIcons();
      InlinePrompts prompts = new InlinePrompts(icons);
      OperationService operations = new OperationService(io, this::onUiThread, new DesktopTrash(), prompts);
      OperationCommands.install(registry, operations, prompts, workspace);
      MainView view = new MainView(workspace, registry, icons, prompts, new OperationsView(operations, icons), io,
            this::onUiThread);

      Scene scene = new Scene((Parent) view.node(), 1440, 900);
      String theme = options.get("theme");
      if (theme == null) {
         Theme.followSystem(scene);
      } else {
         Theme.valueOf(theme.toUpperCase(Locale.ROOT)).apply(scene);
      }
      view.install(scene);
      stage.setTitle("Mandorla");
      stage.setScene(scene);
      stage.show();

      Path home = Path.of(System.getProperty("user.home"));
      left.navigate(option(options, "left", home));
      right.navigate(option(options, "right", home));
      workspace.activate("right".equals(options.get("active")) ? Side.RIGHT : Side.LEFT);
      view.focusActive();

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
   }

   /// Results that arrive while the app is closing are dropped: handling them could start new work.
   private void onUiThread(Runnable task) {
      Platform.runLater(() -> runUnlessClosing(task));
   }

   private void runUnlessClosing(Runnable task) {
      if (!io.isShutdown()) {
         task.run();
      }
   }

   private static Path option(Map<String, String> options, String name, Path fallback) {
      String value = options.get(name);
      return value == null ? fallback : Path.of(value).toAbsolutePath();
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
