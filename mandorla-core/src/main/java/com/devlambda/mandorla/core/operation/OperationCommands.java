package com.devlambda.mandorla.core.operation;

import com.devlambda.mandorla.core.command.CommandRegistry;
import com.devlambda.mandorla.core.command.DefaultCommands;
import com.devlambda.mandorla.core.fs.FileEntry;
import com.devlambda.mandorla.core.panel.PanelModel;
import com.devlambda.mandorla.core.panel.Side;
import com.devlambda.mandorla.core.panel.Workspace;

import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Predicate;

/// Connects the file commands to the operation service, and the panels to its results.
public final class OperationCommands {

   private final CommandRegistry registry;
   private final OperationService service;
   private final Prompts prompts;
   private final Workspace workspace;

   private OperationCommands(CommandRegistry registry, OperationService service, Prompts prompts,
         Workspace workspace) {
      this.registry = registry;
      this.service = service;
      this.prompts = prompts;
      this.workspace = workspace;
   }

   public static void install(CommandRegistry registry, OperationService service, Prompts prompts,
         Workspace workspace) {
      OperationCommands commands = new OperationCommands(registry, service, prompts, workspace);
      Predicate<Workspace> selected = w -> usable(w.active()) && !w.active().selection().isEmpty();
      // What is in an archive can be copied out, but nothing in it changes.
      Predicate<Workspace> changeable = w -> selected.test(w) && !w.active().readOnly();
      Predicate<Workspace> transferable = w -> selected.test(w) && usable(w.inactive()) && !w.inactive().readOnly();
      commands.implement(DefaultCommands.COPY, transferable, commands::copy);
      commands.implement(DefaultCommands.MOVE, w -> transferable.test(w) && !w.active().readOnly(), commands::move);
      commands.implement(DefaultCommands.NEW_FOLDER, w -> usable(w.active()) && !w.active().readOnly(),
            commands::newFolder);
      commands.implement(DefaultCommands.RENAME, changeable, commands::rename);
      commands.implement(DefaultCommands.DELETE, changeable, commands::delete);
      commands.implement(DefaultCommands.PERMISSIONS, w -> changeable.test(w) && !withPermissions(w).isEmpty(),
            commands::permissions);
      UndoCommand.install(registry, service, prompts, workspace);
      service.onFinished(commands::finished);
   }

   private void implement(String id, Predicate<Workspace> enabled, Consumer<Workspace> action) {
      registry.register(registry.find(id).orElseThrow().implemented(enabled, action));
   }

   private void copy(Workspace w) {
      service.start(Job.copy(w.activeSide(), paths(w.active()), w.inactive().location()));
   }

   private void move(Workspace w) {
      service.start(Job.move(w.activeSide(), paths(w.active()), w.inactive().location()));
   }

   private void newFolder(Workspace w) {
      Side side = w.activeSide();
      Path parent = w.active().location();
      prompts.name(side, "New folder", "", n -> Names.problem(parent, n),
            n -> service.start(Job.newFolder(side, parent, n)));
   }

   private void rename(Workspace w) {
      w.active().cursorEntry().ifPresent(e -> askNewName(w.activeSide(), e));
   }

   private void askNewName(Side side, FileEntry entry) {
      prompts.name(side, "Rename", entry.name(), n -> Names.problem(entry.path().getParent(), n),
            n -> startRename(side, entry, n));
   }

   private void startRename(Side side, FileEntry entry, String name) {
      if (!name.equals(entry.name())) service.start(Job.rename(side, entry.path(), name));
   }

   private void permissions(Workspace w) {
      Side side = w.activeSide();
      List<FileEntry> entries = withPermissions(w);
      List<Path> paths = entries.stream()
            .map(FileEntry::path)
            .toList();
      prompts.permissions(side, "Permissions of " + describe(paths),
            entries.stream()
                  .flatMap(e -> e.unix().stream())
                  .toList(),
            change -> service.start(Job.attributes(side, paths, change)));
   }

   /// Links are passed over: they have no permissions of their own, and what they point to was not chosen.
   private static List<FileEntry> withPermissions(Workspace w) {
      return w.active().selection().stream()
            .filter(e -> !e.link() && e.unix().isPresent())
            .toList();
   }

   private void delete(Workspace w) {
      Side side = w.activeSide();
      List<Path> paths = paths(w.active());
      service.checkTrash(paths, objections -> confirmDelete(side, paths, objections));
   }

   private void confirmDelete(Side side, List<Path> paths, Map<Path, String> objections) {
      if (objections.isEmpty()) {
         prompts.confirm(side, "Delete " + describe(paths) + "?", "Goes to the " + service.trashName(), "Delete",
               () -> service.start(Job.trash(side, paths)));
         return;
      }
      List<Path> permanent = List.copyOf(objections.keySet());
      List<Path> recyclable = paths.stream()
            .filter(p -> !objections.containsKey(p))
            .toList();
      String rest = "";
      if (!recyclable.isEmpty()) rest = "\nGoes to the " + service.trashName() + ": " + describe(recyclable);
      prompts.confirmPermanent(side, "Delete " + describe(permanent) + " permanently?",
            String.join("\n", new LinkedHashSet<>(objections.values())) + rest, "Delete permanently",
            () -> startDelete(side, recyclable, permanent));
   }

   private void startDelete(Side side, List<Path> recyclable, List<Path> permanent) {
      if (!recyclable.isEmpty()) service.start(Job.trash(side, recyclable));
      service.start(Job.delete(side, permanent));
   }

   static String describe(List<Path> paths) {
      return paths.size() == 1 ? paths.getFirst().getFileName().toString() : paths.size() + " items";
   }

   private void finished(Job job) {
      PanelModel origin = workspace.panel(job.side());
      PanelModel opposite = workspace.panel(job.side().opposite());
      boolean undo = job.kind() == Job.Kind.UNDO;
      // The Properties pane shows the marked files, and goes on showing them after a change.
      if (job.succeeded() && !undo && job.kind() != Job.Kind.PROPERTIES) origin.unmark(job.sources());
      refresh(origin, job, true);
      refresh(opposite, job, undo);
   }

   private static void refresh(PanelModel panel, Job job, boolean cursorOnResult) {
      if (cursorOnResult && job.succeeded() && job.name() != null && job.target().equals(panel.location())) {
         panel.refresh(job.name());
      } else {
         panel.refresh();
      }
   }

   private static boolean usable(PanelModel panel) {
      return panel.location() != null && panel.error().isEmpty();
   }

   private static List<Path> paths(PanelModel panel) {
      return panel.selection().stream()
            .map(FileEntry::path)
            .toList();
   }
}
