package com.devlambda.mandorla.ui;

import com.devlambda.mandorla.core.operation.Progress;

import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/**
 * The running and queued operations, one row each with progress and a cancel button. Takes no room when empty.
 */
public final class OperationsDock extends VBox {

   public OperationsDock() {
      getStyleClass().add("operations-dock");
      setVisible(false);
      setManaged(false);
   }

   Row add(String title) {
      Row row = new Row(title);
      getChildren().add(row);
      setVisible(true);
      setManaged(true);

      return row;
   }

   void remove(Row row) {
      getChildren().remove(row);

      if (getChildren().isEmpty()) {
         setVisible(false);
         setManaged(false);
      }
   }

   /** One operation. */
   static final class Row extends HBox {

      private static final double BAR_WIDTH = 220;

      private final Label title = new Label();
      private final ProgressBar bar = new ProgressBar(0);
      private final Label current = new Label("Waiting...");
      private final Button cancel = new Button("Cancel");

      private Row(String title) {
         this.title.setText(title);
         this.title.setMinWidth(260);
         bar.setPrefWidth(BAR_WIDTH);
         current.getStyleClass().add("secondary");
         HBox.setHgrow(current, Priority.ALWAYS);
         current.setMaxWidth(Double.MAX_VALUE);

         getStyleClass().add("operation-row");
         setAlignment(Pos.CENTER_LEFT);
         setSpacing(12);
         getChildren().addAll(this.title, bar, current, cancel);
      }

      void onCancel(Runnable action) {
         cancel.setOnAction(event -> cancelPressed(action));
      }

      private void cancelPressed(Runnable action) {
         cancel.setDisable(true);
         current.setText("Cancelling...");
         action.run();
      }

      void update(Progress progress) {
         bar.setProgress(progress.fraction());

         if (progress.current() != null && !cancel.isDisabled()) {
            current.setText(progress.current().toString());
         }
      }
   }
}
