package com.devlambda.mandorla.ui.view;

import com.devlambda.mandorla.core.operation.Job;
import com.devlambda.mandorla.core.operation.OperationService;
import com.devlambda.mandorla.core.panel.Side;
import com.devlambda.mandorla.ui.View;
import com.devlambda.mandorla.ui.icon.IconSet;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.util.Duration;

import java.util.List;
import java.util.stream.Collectors;

/// The running job (direction, progress, stop) and, after a problem, what could not be done.
public final class OperationsView implements View {

   private static final int MAX_LISTED = 12;

   private final OperationService service;
   private final IconSet icons;
   private final HBox root = new HBox();
   private final HBox running = new HBox();
   private final HBox problem = new HBox();
   private final StackPane direction = new StackPane();
   private final Label title = new Label();
   private final ProgressBar bar = new ProgressBar(0);
   private final Label percent = new Label();
   private final Label problemText = new Label();
   private final Tooltip problemDetails = new Tooltip();
   /// Polls instead of listening, so that a fast copy cannot flood the UI thread with events.
   private final Timeline poll = new Timeline(new KeyFrame(Duration.millis(100), e -> progress()));

   public OperationsView(OperationService service, IconSet icons) {
      this.service = service;
      this.icons = icons;
      root.getStyleClass().add("operations");
      running.getStyleClass().addAll("operation", "running");
      problem.getStyleClass().addAll("operation", "problem");
      percent.getStyleClass().add("percent");
      percent.setAlignment(Pos.CENTER_RIGHT);
      running.getChildren().addAll(direction, title, bar, percent, close("Stop", service::cancelRunning));
      problemDetails.setShowDelay(Duration.millis(150));
      problemDetails.setShowDuration(Duration.INDEFINITE);
      Tooltip.install(problem, problemDetails);
      problem.getChildren().addAll(icons.icon("warning", 16), problemText, close("Dismiss", this::dismiss));
      poll.setCycleCount(Animation.INDEFINITE);
      service.onQueueChanged(this::queueChanged);
      service.onFinished(this::finished);
   }

   @Override
   public Node node() {
      return root;
   }

   private Button close(String tooltip, Runnable action) {
      Button button = new Button(null, icons.icon("close", 12));
      button.getStyleClass().add("operation-close");
      button.setFocusTraversable(false);
      button.setTooltip(new Tooltip(tooltip));
      button.setOnAction(e -> action.run());
      return button;
   }

   private void queueChanged() {
      root.getChildren().remove(running);
      poll.stop();
      service.running().ifPresent(this::show);
   }

   private void show(Job job) {
      direction.getChildren().setAll(icons.icon(icon(job), 16));
      String more = service.waiting() == 0 ? "" : "  +" + service.waiting();
      title.setText(describe(job) + more);
      root.getChildren().addFirst(running);
      progress();
      poll.play();
   }

   private void progress() {
      double value = service.running().map(Job::progress).orElse(0.0);
      bar.setProgress(value);
      percent.setText(Math.round(value * 100) + "%");
   }

   private void finished(Job job) {
      List<Job.Failure> failures = job.failures();
      if (failures.isEmpty()) return;
      Job.Failure first = failures.getFirst();
      if (failures.size() == 1) problemText.setText(name(first) + ": " + first.reason());
      else problemText.setText(failures.size() + " items could not be " + participle(job.kind()));
      problemDetails.setText(
            failures.stream()
                  .limit(MAX_LISTED)
                  .map(f -> f.path() + "\n   " + f.reason())
                  .collect(Collectors.joining("\n", "", failures.size() > MAX_LISTED ? "\n…" : "")));
      root.getChildren().remove(problem);
      root.getChildren().add(problem);
   }

   private void dismiss() {
      root.getChildren().remove(problem);
   }

   private static String icon(Job job) {
      if (job.kind() == Job.Kind.UNDO) return "undo";
      if (job.kind() == Job.Kind.TRASH || job.kind() == Job.Kind.DELETE) return "trash";
      return job.side() == Side.LEFT ? "arrowRight" : "arrowLeft";
   }

   private static String describe(Job job) {
      int count = job.sources().size();
      String what = count == 1 ? job.sources().getFirst().getFileName().toString() : count + " items";
      return switch (job.kind()) {
         case COPY -> "Copying " + what;
         case MOVE -> "Moving " + what;
         case TRASH, DELETE -> "Deleting " + what;
         case UNDO -> "Undoing " + what;
         default -> what;
      };
   }

   private static String participle(Job.Kind kind) {
      return switch (kind) {
         case COPY -> "copied";
         case MOVE -> "moved";
         case TRASH, DELETE -> "deleted";
         case UNDO -> "undone";
         default -> "changed";
      };
   }

   private static String name(Job.Failure failure) {
      return failure.path().getFileName().toString();
   }
}
