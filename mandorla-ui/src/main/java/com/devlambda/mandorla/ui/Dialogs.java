package com.devlambda.mandorla.ui;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import com.devlambda.mandorla.core.operation.Conflict;
import com.devlambda.mandorla.core.operation.ConflictAction;
import com.devlambda.mandorla.core.operation.ErrorAction;
import com.devlambda.mandorla.core.operation.OperationResult;
import com.devlambda.mandorla.core.operation.Resolution;

import javafx.geometry.Insets;
import javafx.scene.control.Alert;
import javafx.scene.control.Alert.AlertType;
import javafx.scene.control.ButtonBar.ButtonData;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TextInputDialog;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

/**
 * The application's dialogs. All must be shown on the JavaFX thread (see {@link FxCalls}); each is modal over
 * {@code owner} and uses the owner's stylesheets so it follows the theme.
 */
final class Dialogs {

   private static final int MAX_LISTED = 12;

   private Dialogs() {
   }

   /** Asks for one line of text; empty if the user cancels. */
   static Optional<String> askText(Window owner, String title, String header, String label, String initial) {
      TextInputDialog dialog = new TextInputDialog(initial);
      dialog.setTitle(title);
      dialog.setHeaderText(header);
      dialog.setContentText(label);
      dialog.getEditor().setPrefColumnCount(40);
      style(dialog, owner);

      return dialog.showAndWait();
   }

   static boolean confirm(Window owner, String title, String header, String content, String confirmLabel) {
      ButtonType confirm = new ButtonType(confirmLabel, ButtonData.OK_DONE);
      Alert alert = new Alert(AlertType.CONFIRMATION, content, confirm, ButtonType.CANCEL);
      alert.setTitle(title);
      alert.setHeaderText(header);
      style(alert, owner);

      return alert.showAndWait().filter(button -> button == confirm).isPresent();
   }

   /** Closing the dialog counts as aborting the operation. */
   static Resolution resolveConflict(Window owner, Conflict conflict) {
      ButtonType overwrite = new ButtonType("Overwrite", ButtonData.OK_DONE);
      ButtonType newer = new ButtonType("If newer", ButtonData.OTHER);
      ButtonType keepBoth = new ButtonType("Keep both", ButtonData.OTHER);
      ButtonType skip = new ButtonType("Skip", ButtonData.OTHER);
      ButtonType abort = new ButtonType("Abort", ButtonData.CANCEL_CLOSE);

      CheckBox applyToAll = new CheckBox("Do this for all remaining conflicts");
      VBox content = new VBox(8, describe("Existing", conflict.target(), conflict.targetSize(),
            conflict.targetModified(), conflict.targetIsDirectory()),
            describe("New", conflict.source(), conflict.sourceSize(), conflict.sourceModified(), false), applyToAll);
      content.setPadding(new Insets(4, 0, 0, 0));

      Alert alert = new Alert(AlertType.CONFIRMATION, "", overwrite, newer, keepBoth, skip, abort);
      alert.setTitle("File exists");
      alert.setHeaderText("'" + conflict.target().getFileName() + "' already exists");
      alert.getDialogPane().setContent(content);
      style(alert, owner);

      ButtonType answer = alert.showAndWait().orElse(abort);

      return new Resolution(actionOf(answer, overwrite, newer, keepBoth, skip), applyToAll.isSelected());
   }

   /** Closing the dialog counts as aborting the operation. */
   static ErrorAction handleError(Window owner, Path path, IOException error) {
      ButtonType retry = new ButtonType("Retry", ButtonData.OK_DONE);
      ButtonType skip = new ButtonType("Skip", ButtonData.OTHER);
      ButtonType skipAll = new ButtonType("Skip all", ButtonData.OTHER);
      ButtonType abort = new ButtonType("Abort", ButtonData.CANCEL_CLOSE);

      Alert alert = new Alert(AlertType.ERROR, path + "\n\n" + message(error), retry, skip, skipAll, abort);
      alert.setTitle("Error");
      alert.setHeaderText("The operation hit a problem");
      style(alert, owner);

      ButtonType answer = alert.showAndWait().orElse(abort);

      if (answer == retry) {
         return ErrorAction.RETRY;
      }

      if (answer == skip) {
         return ErrorAction.SKIP;
      }

      return answer == skipAll ? ErrorAction.SKIP_ALL : ErrorAction.ABORT;
   }

   /** Tells the user what could not be done; nothing is shown for an operation that went through cleanly. */
   static void showProblems(Window owner, String title, OperationResult result) {
      List<OperationResult.Failure> failures = result.failures();

      if (failures.isEmpty()) {
         return;
      }

      StringBuilder text = new StringBuilder();

      for (OperationResult.Failure failure : failures.stream().limit(MAX_LISTED).toList()) {
         String where = failure.path() == null ? "" : failure.path() + ": ";
         text.append(where).append(failure.message()).append('\n');
      }

      if (failures.size() > MAX_LISTED) {
         text.append("...and ").append(failures.size() - MAX_LISTED).append(" more\n");
      }

      Alert alert = new Alert(AlertType.WARNING, text.toString(), ButtonType.OK);
      alert.setTitle(title);
      alert.setHeaderText(result.status() == OperationResult.Status.FAILED ? title + " failed"
            : title + " finished with problems");
      style(alert, owner);
      alert.showAndWait();
   }

   private static ConflictAction actionOf(ButtonType answer, ButtonType overwrite, ButtonType newer,
         ButtonType keepBoth, ButtonType skip) {
      if (answer == overwrite) {
         return ConflictAction.OVERWRITE;
      }

      if (answer == newer) {
         return ConflictAction.OVERWRITE_IF_NEWER;
      }

      if (answer == keepBoth) {
         return ConflictAction.KEEP_BOTH;
      }

      return answer == skip ? ConflictAction.SKIP : ConflictAction.ABORT;
   }

   private static Label describe(String heading, Path path, long size, Instant modified, boolean directory) {
      String detail = directory ? "folder" : EntryFormat.size(size);

      return new Label(heading + ": " + path + "\n" + detail + ", modified " + EntryFormat.modified(modified));
   }

   private static String message(IOException error) {
      String message = error.getMessage();

      return message == null ? error.getClass().getSimpleName() : message;
   }

   private static void style(Dialog<?> dialog, Window owner) {
      dialog.initOwner(owner);
      dialog.getDialogPane().getStylesheets().setAll(owner.getScene().getStylesheets());
   }
}
