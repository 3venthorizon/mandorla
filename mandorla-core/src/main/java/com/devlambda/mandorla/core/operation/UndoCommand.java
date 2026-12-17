package com.devlambda.mandorla.core.operation;

import com.devlambda.mandorla.core.command.CommandRegistry;
import com.devlambda.mandorla.core.command.DefaultCommands;
import com.devlambda.mandorla.core.panel.Side;
import com.devlambda.mandorla.core.panel.Workspace;

import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Set;

/// Undoes the latest file operation, then the one before it, and so on. Forgotten when the app closes.
final class UndoCommand {

   private static final int REMEMBERED = 50;

   private final OperationService service;
   private final Prompts prompts;
   private final Workspace workspace;
   private final Deque<Job> history = new ArrayDeque<>();

   private UndoCommand(OperationService service, Prompts prompts, Workspace workspace) {
      this.service = service;
      this.prompts = prompts;
      this.workspace = workspace;
   }

   static void install(CommandRegistry registry, OperationService service, Prompts prompts, Workspace workspace) {
      UndoCommand command = new UndoCommand(service, prompts, workspace);
      registry.register(registry.find(DefaultCommands.UNDO).orElseThrow()
            .implemented(w -> command.possible(), w -> command.undo()));
      service.onFinished(command::finished);
   }

   /// Not while something runs: it would be unclear whether that is what should be undone.
   private boolean possible() {
      return !history.isEmpty() && service.running().isEmpty();
   }

   private void undo() {
      Job last = history.getLast();
      Side side = workspace.activeSide();
      switch (last.kind()) {
         // Going on to what came before would surprise: the user means the deletion.
         case TRASH -> explain(last, "Restore from the " + service.trashName(),
               "Mandorla Commander cannot bring back " + describe(last.sources()));
         case DELETE -> explain(last, "Deleted permanently", describe(last.sources()) + " cannot be brought back");
         case COPY -> service.checkUndo(last, objections -> confirmCopy(side, last, objections));
         default -> start(side, last, Set.of());
      }
   }

   private void explain(Job job, String title, String detail) {
      history.remove(job);
      prompts.notice(workspace.activeSide(), title, detail);
   }

   private void confirmCopy(Side side, Job copy, Map<Path, String> objections) {
      if (objections.isEmpty()) {
         start(side, copy, Set.of());
         return;
      }
      Set<Path> permanent = Set.copyOf(objections.keySet());
      prompts.confirmPermanent(side, "Undo copying: delete " + describe(List.copyOf(permanent)) + " permanently?",
            String.join("\n", Set.copyOf(objections.values())) + "\nThe originals stay", "Delete permanently",
            () -> start(side, copy, permanent));
   }

   /// Checks the history again, as the key may have been pressed twice before the first press took effect.
   private void start(Side side, Job job, Set<Path> permanent) {
      if (history.remove(job)) {
         service.start(Job.undo(side, job, permanent));
      }
   }

   private void finished(Job job) {
      switch (job.kind()) {
         case UNDO -> undone(job);
         case TRASH, DELETE -> {
            if (!job.failures().stream().map(Job.Failure::path).toList().containsAll(job.sources())) {
               remember(job);
            }
         }
         default -> remember(job);
      }
   }

   private void undone(Job undo) {
      if (undo.cancelled()) {
         remember(undo.original());
      } else if (undo.succeeded() && !shown(undo.target())) {
         prompts.success(undo.side(), "Undone", "In " + undo.target());
      }
   }

   private void remember(Job job) {
      boolean deletion = job.kind() == Job.Kind.TRASH || job.kind() == Job.Kind.DELETE;
      if (!deletion && job.steps().isEmpty()) {
         return;
      }
      history.add(job);
      if (history.size() > REMEMBERED) {
         history.removeFirst();
      }
   }

   private boolean shown(Path folder) {
      return Arrays.stream(Side.values()).anyMatch(s -> folder.equals(workspace.panel(s).location()));
   }

   private static String describe(List<Path> paths) {
      return OperationCommands.describe(paths);
   }
}
