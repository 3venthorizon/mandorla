package com.devlambda.mandorla.ui;

import java.nio.file.Path;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import com.devlambda.mandorla.core.AppInfo;
import com.devlambda.mandorla.core.command.CommandRegistry;
import com.devlambda.mandorla.core.command.FileCommands;
import com.devlambda.mandorla.core.command.PanelCommands;
import com.devlambda.mandorla.core.fs.DirectoryService;
import com.devlambda.mandorla.core.operation.OperationEngine;
import com.devlambda.mandorla.core.panel.PanelState;
import com.devlambda.mandorla.core.panel.Workspace;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.stage.Stage;

/**
 * JavaFX application: wires the core services to the main window. Directories are read on virtual threads and the
 * results are delivered on the JavaFX thread.
 */
public class MandorlaApplication extends Application {

   private static final double WIDTH = 1200;
   private static final double HEIGHT = 720;

   private final ExecutorService loadExecutor = Executors.newVirtualThreadPerTaskExecutor();

   private Stage primaryStage;

   public MandorlaApplication() {
   }

   @Override
   public void start(Stage stage) {
      primaryStage = stage;
      Workspace workspace = new Workspace(newPanel(), newPanel());
      CommandRegistry registry = new CommandRegistry();
      PanelCommands.register(registry, workspace, this::openWithDefaultApplication, this::askPattern);
      MainWindow window = new MainWindow(workspace, registry);
      FileCommands.register(registry, workspace,
            new OperationController(stage, new OperationEngine(loadExecutor), window.dock()));

      Scene scene = new Scene(window, WIDTH, HEIGHT);
      new ThemeManager(scene).install();
      CommandDispatcher.install(scene, registry);

      stage.setTitle(AppInfo.NAME);
      stage.setScene(scene);
      stage.show();

      Path home = Path.of(System.getProperty("user.home"));
      workspace.left().navigate(home);
      workspace.right().navigate(home);
      window.focusActivePanel();
   }

   @Override
   public void stop() {
      loadExecutor.shutdownNow();
   }

   private PanelState newPanel() {
      return new PanelState(new DirectoryService(), loadExecutor, Platform::runLater);
   }

   private void openWithDefaultApplication(Path file) {
      getHostServices().showDocument(file.toUri().toString());
   }

   private Optional<String> askPattern(String title) {
      String header = title + " matching (wildcards * and ?; separate several with ; )";

      return Dialogs.askText(primaryStage, title, header, "Pattern:", "*");
   }
}
