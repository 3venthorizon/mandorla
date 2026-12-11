package com.devlambda.mandorla.core.command;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import com.devlambda.mandorla.core.fs.FsEntry;
import com.devlambda.mandorla.core.operation.Operation;

/**
 * What the file commands need from the application: the questions they ask the user and a way to run an operation.
 * Implemented by the UI; all methods are called on the UI thread.
 */
public interface FileOperationHost {

   /** Asks where to copy or move {@code items} to; empty if the user cancels. {@code verb} is "Copy" or "Move". */
   Optional<Path> askTargetFolder(String verb, List<FsEntry> items, Path suggested);

   /** Asks for a name (new folder, rename); empty if the user cancels. */
   Optional<String> askName(String title, String label, String initial);

   /** Asks whether to permanently delete {@code items}. */
   boolean confirmDelete(List<FsEntry> items);

   /** Queues the operation; {@code afterwards} runs on the UI thread when it has ended, whatever the outcome. */
   void start(Operation operation, Runnable afterwards);
}
