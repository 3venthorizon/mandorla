package com.devlambda.mandorla.ui;

import java.nio.file.FileSystems;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import com.devlambda.mandorla.core.command.FileOperationHost;
import com.devlambda.mandorla.core.fs.FsEntry;
import com.devlambda.mandorla.core.operation.Operation;
import com.devlambda.mandorla.core.operation.OperationEngine;
import com.devlambda.mandorla.core.operation.OperationJob;
import com.devlambda.mandorla.core.operation.OperationResult;

import javafx.application.Platform;
import javafx.stage.Window;

/**
 * Connects the file commands to the screen: asks the questions in dialogs and shows each started operation in the
 * {@link OperationsDock} while the engine runs it.
 */
final class OperationController implements FileOperationHost {

   private static final int MAX_LISTED = 12;

   private final Window owner;
   private final OperationEngine engine;
   private final OperationsDock dock;

   OperationController(Window owner, OperationEngine engine, OperationsDock dock) {
      this.owner = owner;
      this.engine = engine;
      this.dock = dock;
   }

   @Override
   public Optional<Path> askTargetFolder(String verb, List<FsEntry> items, Path suggested) {
      String header = verb + " " + describe(items) + " to:";

      return Dialogs.askText(owner, verb, header, "Folder:", suggested.toString())
            .map(String::trim)
            .flatMap(OperationController::toPath);
   }

   @Override
   public Optional<String> askName(String title, String label, String initial) {
      return Dialogs.askText(owner, title, title, label, initial);
   }

   @Override
   public boolean confirmDelete(List<FsEntry> items) {
      StringBuilder names = new StringBuilder();

      for (FsEntry item : items.stream().limit(MAX_LISTED).toList()) {
         names.append(item.name()).append(item.isDirectory() ? "/" : "").append('\n');
      }

      if (items.size() > MAX_LISTED) {
         names.append("...and ").append(items.size() - MAX_LISTED).append(" more\n");
      }

      names.append("\nThis cannot be undone.");

      return Dialogs.confirm(owner, "Delete", "Permanently delete " + describe(items) + "?", names.toString(),
            "Delete");
   }

   @Override
   public void start(Operation operation, Runnable afterwards) {
      String title = describe(operation);
      OperationsDock.Row row = dock.add(title);
      OperationJob job = engine.submit(operation, new DialogInteraction(owner),
            progress -> Platform.runLater(() -> row.update(progress)));
      row.onCancel(job::cancel);
      job.result().thenAccept(result -> Platform.runLater(() -> finish(row, title, result, afterwards)));
   }

   private void finish(OperationsDock.Row row, String title, OperationResult result, Runnable afterwards) {
      dock.remove(row);
      Dialogs.showProblems(owner, title, result);
      afterwards.run();
   }

   private static Optional<Path> toPath(String text) {
      try {
         return text.isEmpty() ? Optional.empty() : Optional.of(FileSystems.getDefault().getPath(text));
      } catch (InvalidPathException e) {
         return Optional.empty();
      }
   }

   private static String describe(List<FsEntry> items) {
      return items.size() == 1 ? "'" + items.get(0).name() + "'" : items.size() + " items";
   }

   private static String describe(Operation operation) {
      return switch (operation) {
         case Operation.Copy copy -> "Copy " + copy.sources().size() + " to " + copy.targetDirectory();
         case Operation.Move move -> "Move " + move.sources().size() + " to " + move.targetDirectory();
         case Operation.Delete delete -> "Delete " + delete.paths().size();
         case Operation.MakeDirectory make -> "New folder " + make.directory().getFileName();
         case Operation.Rename rename -> "Rename " + rename.source().getFileName();
      };
   }
}
