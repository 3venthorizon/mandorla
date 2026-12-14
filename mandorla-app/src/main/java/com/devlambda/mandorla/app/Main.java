package com.devlambda.mandorla.app;

import com.devlambda.mandorla.core.command.CommandRegistry;
import com.devlambda.mandorla.core.command.DefaultCommands;
import com.devlambda.mandorla.core.fs.FileSource;
import com.devlambda.mandorla.core.fs.NioFileSource;
import com.devlambda.mandorla.core.panel.PanelModel;
import com.devlambda.mandorla.core.panel.Side;
import com.devlambda.mandorla.core.panel.Workspace;
import com.devlambda.mandorla.ui.HostServicesOpener;
import com.devlambda.mandorla.ui.Theme;
import com.devlambda.mandorla.ui.icon.LineIcons;
import com.devlambda.mandorla.ui.view.MainView;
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

/// The composition root: the only place that chooses implementations.
///
/// Options: `--left=DIR`, `--right=DIR`, `--active=left|right`, `--theme=light|dark` (default: follow the OS),
/// and `--snapshot=FILE.png`, which renders the window once both panels have loaded, saves it and exits.
public final class Main extends Application {

   private final ExecutorService io = Executors.newVirtualThreadPerTaskExecutor();

   public static void main(String[] args) {
      launch(args);
   }

   @Override
   public void start(Stage stage) {
      Map<String, String> options = getParameters().getNamed();
      FileSource source = new NioFileSource();
      PanelModel left = new PanelModel(source, io, Platform::runLater);
      PanelModel right = new PanelModel(source, io, Platform::runLater);
      Workspace workspace = new Workspace(left, right);
      CommandRegistry registry = DefaultCommands.create(new HostServicesOpener(getHostServices()));
      MainView view = new MainView(workspace, registry, new LineIcons(), io, Platform::runLater);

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
      if (snapshot != null) {
         PauseTransition wait = new PauseTransition(Duration.seconds(2));
         wait.setOnFinished(e -> snapshot(scene, Path.of(snapshot)));
         wait.play();
      }
   }

   @Override
   public void stop() {
      io.shutdownNow();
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
