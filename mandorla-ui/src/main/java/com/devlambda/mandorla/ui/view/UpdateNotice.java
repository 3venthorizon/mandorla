package com.devlambda.mandorla.ui.view;

import com.devlambda.mandorla.core.command.Command;
import com.devlambda.mandorla.core.command.CommandRegistry;
import com.devlambda.mandorla.core.command.DefaultCommands;
import com.devlambda.mandorla.core.update.Asset;
import com.devlambda.mandorla.core.update.Release;
import com.devlambda.mandorla.core.update.Updates;
import com.devlambda.mandorla.ui.View;
import com.devlambda.mandorla.ui.icon.IconSet;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.PauseTransition;
import javafx.animation.Timeline;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.util.Duration;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Optional;
import java.util.concurrent.Executor;
import java.util.function.Consumer;

/// Offers a newer version in the status bar. The Windows installation downloads and starts its installer; any other
/// opens the release's page.
public final class UpdateNotice implements View {

   private final Updates updates;
   private final IconSet icons;
   private final Consumer<String> browser;
   private final Installer installer;
   private final Executor io;
   private final Executor ui;
   private final HBox root = new HBox();
   private final Label text = new Label();
   private final Tooltip notes = new Tooltip();
   private final Button action = new Button();
   private final ProgressBar bar = new ProgressBar(0);
   private final PauseTransition fade = new PauseTransition(Duration.seconds(5));
   private volatile double done;
   /// Polls instead of listening, so that the download cannot flood the UI thread.
   private final Timeline poll = new Timeline(new KeyFrame(Duration.millis(100), e -> bar.setProgress(done)));
   private Release offered;
   private boolean downloading;

   /// Starts a downloaded installer, and closes the app so that the installer can replace it.
   @FunctionalInterface
   public interface Installer {

      void start(Path installer) throws IOException;
   }

   /// `browser` opens a web address.
   public UpdateNotice(CommandRegistry registry, Updates updates, IconSet icons, Consumer<String> browser,
         Installer installer, Executor io, Executor ui) {
      this.updates = updates;
      this.icons = icons;
      this.browser = browser;
      this.installer = installer;
      this.io = io;
      this.ui = ui;
      Command command = registry.find(DefaultCommands.CHECK_UPDATES).orElseThrow();
      registry.register(command.implemented(w -> !downloading, w -> check(true)));
      root.getStyleClass().addAll("operation", "update");
      action.getStyleClass().add("update-action");
      action.setFocusTraversable(false);
      action.setOnAction(e -> act());
      notes.setShowDelay(Duration.millis(150));
      notes.setShowDuration(Duration.INDEFINITE);
      notes.setWrapText(true);
      notes.setMaxWidth(480);
      fade.setOnFinished(e -> hide());
      poll.setCycleCount(Animation.INDEFINITE);
      hide();
   }

   @Override
   public Node node() {
      return root;
   }

   /// Asks GitHub in the background. With `report`, also says when there is nothing newer or GitHub cannot be reached;
   /// otherwise only a newer version is shown.
   public void check(boolean report) {
      if (!downloading) io.execute(() -> ask(report));
   }

   private void ask(boolean report) {
      try {
         Optional<Release> newer = updates.newer();
         ui.execute(() -> answered(newer, report));
      } catch (IOException e) {
         if (report) ui.execute(() -> problem("Could not check for updates: " + e.getMessage()));
      }
   }

   private void answered(Optional<Release> newer, boolean report) {
      if (downloading) return;
      if (newer.isPresent()) offer(newer.get());
      else if (report) upToDate();
   }

   private void offer(Release release) {
      offered = release;
      boolean installs = updates.installer(release).isPresent();
      text.setText("Version " + release.version() + " is available");
      if (installs) {
         action.setText("Update");
         action.setTooltip(new Tooltip("Download and install it; Mandorla Commander closes"));
      } else {
         action.setText("Release page");
         action.setTooltip(new Tooltip("Open the page to download it"));
      }
      notes.setText(release.notes().isBlank() ? release.page().toString() : release.notes().strip());
      Tooltip.install(text, notes);
      show("download", text, action, close());
   }

   private void upToDate() {
      text.setText("Version " + updates.current() + " is the latest");
      Tooltip.uninstall(text, notes);
      show("check", text, close());
      fade.playFromStart();
   }

   private void problem(String message) {
      text.setText(message);
      Tooltip.uninstall(text, notes);
      show("warning", text, close());
   }

   private void act() {
      Optional<Asset> asset = updates.installer(offered);
      if (asset.isEmpty()) {
         browser.accept(offered.page().toString());
         hide();
         return;
      }
      downloading = true;
      done = 0;
      bar.setProgress(0);
      text.setText("Downloading version " + offered.version());
      show("download", text, bar);
      poll.play();
      Release release = offered;
      io.execute(() -> download(release, asset.get()));
   }

   private void download(Release release, Asset asset) {
      try {
         Path file = updates.download(release, asset, share -> done = share);
         ui.execute(() -> downloaded(file));
      } catch (IOException e) {
         ui.execute(() -> downloadFailed(e.getMessage()));
      }
   }

   private void downloaded(Path file) {
      poll.stop();
      bar.setProgress(1);
      text.setText("Starting the installer");
      try {
         installer.start(file);
      } catch (IOException e) {
         downloadFailed("The installer did not start: " + e.getMessage());
      }
   }

   private void downloadFailed(String reason) {
      poll.stop();
      downloading = false;
      problem("The update failed: " + reason);
   }

   private Button close() {
      Button button = new Button(null, icons.icon("close", 12));
      button.getStyleClass().add("operation-close");
      button.setFocusTraversable(false);
      button.setTooltip(new Tooltip("Dismiss"));
      button.setOnAction(e -> hide());
      return button;
   }

   private void show(String icon, Node... nodes) {
      fade.stop();
      root.getChildren().setAll(icons.icon(icon, 16));
      root.getChildren().addAll(nodes);
      root.setVisible(true);
      root.setManaged(true);
   }

   private void hide() {
      fade.stop();
      root.setVisible(false);
      root.setManaged(false);
   }
}
