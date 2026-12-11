package com.devlambda.mandorla.core.command;

import java.nio.file.Path;
import java.util.List;

import com.devlambda.mandorla.core.fs.FileNames;
import com.devlambda.mandorla.core.fs.FsEntry;
import com.devlambda.mandorla.core.operation.Operation;
import com.devlambda.mandorla.core.panel.PanelState;
import com.devlambda.mandorla.core.panel.Workspace;

/**
 * The file operation commands: copy, move, rename, new folder and delete. Copy and move go from the active panel to
 * the folder of the inactive one, and act on the marked entries or, if none, the one under the cursor. Delete is
 * permanent until trash support exists.
 */
public final class FileCommands {

   private FileCommands() {
   }

   public static void register(CommandRegistry registry, Workspace workspace, FileOperationHost host) {
      registry.register(Command.of("file.copy", "Copy", () -> transfer(workspace, host, false), "F5", "Mod+C",
            "Mod+V").enabledWhen(() -> canTransfer(workspace)));
      registry.register(Command.of("file.move", "Move", () -> transfer(workspace, host, true), "F6", "Mod+X")
            .enabledWhen(() -> canTransfer(workspace)));
      registry.register(Command.of("file.rename", "Rename", () -> rename(workspace, host), "F2", "Shift+F6")
            .enabledWhen(() -> workspace.active().cursorEntry().isPresent()));
      registry.register(Command.of("file.mkdir", "New folder", () -> makeDirectory(workspace, host), "F7")
            .enabledWhen(() -> workspace.active().location().isPresent()));
      registry.register(Command.of("file.delete", "Delete", () -> delete(workspace, host), "F8", "Shift+F8")
            .enabledWhen(() -> !workspace.active().operationTargets().isEmpty()));
   }

   private static boolean canTransfer(Workspace workspace) {
      return !workspace.active().operationTargets().isEmpty() && workspace.inactive().location().isPresent();
   }

   private static void transfer(Workspace workspace, FileOperationHost host, boolean move) {
      PanelState from = workspace.active();
      PanelState to = workspace.inactive();
      List<FsEntry> items = from.operationTargets();
      Path suggested = to.location().orElse(null);

      if (items.isEmpty() || suggested == null) {
         return;
      }

      String verb = move ? "Move" : "Copy";
      host.askTargetFolder(verb, items, suggested)
            .ifPresent(target -> startTransfer(from, to, items, target, move, host));
   }

   private static void startTransfer(PanelState from, PanelState to, List<FsEntry> items, Path target, boolean move,
         FileOperationHost host) {
      List<Path> paths = items.stream().map(FsEntry::path).toList();
      Operation operation = move ? new Operation.Move(paths, target) : new Operation.Copy(paths, target);

      host.start(operation, () -> afterTransfer(from, to));
   }

   private static void afterTransfer(PanelState from, PanelState to) {
      from.clearMarks();
      from.refresh();
      to.refresh();
   }

   private static void rename(Workspace workspace, FileOperationHost host) {
      PanelState panel = workspace.active();
      FsEntry entry = panel.cursorEntry().orElse(null);

      if (entry != null) {
         host.askName("Rename", "New name:", entry.name())
               .filter(name -> !name.equals(entry.name()))
               .ifPresent(name -> startRename(panel, entry, name, host));
      }
   }

   private static void startRename(PanelState panel, FsEntry entry, String name, FileOperationHost host) {
      Path renamed = entry.path().resolveSibling(name);
      host.start(new Operation.Rename(entry.path(), name), () -> panel.refresh(renamed));
   }

   private static void makeDirectory(Workspace workspace, FileOperationHost host) {
      PanelState panel = workspace.active();
      Path location = panel.location().orElse(null);

      if (location != null) {
         host.askName("New folder", "Name:", "")
               .map(String::trim)
               .filter(FileNames::isValid)
               .ifPresent(name -> startMakeDirectory(panel, location.resolve(name), host));
      }
   }

   private static void startMakeDirectory(PanelState panel, Path directory, FileOperationHost host) {
      host.start(new Operation.MakeDirectory(directory), () -> panel.refresh(directory));
   }

   private static void delete(Workspace workspace, FileOperationHost host) {
      PanelState from = workspace.active();
      PanelState other = workspace.inactive();
      List<FsEntry> items = from.operationTargets();

      if (!items.isEmpty() && host.confirmDelete(items)) {
         List<Path> paths = items.stream().map(FsEntry::path).toList();
         host.start(new Operation.Delete(paths), () -> afterTransfer(from, other));
      }
   }
}
