package com.devlambda.mandorla.core.operation;

import com.devlambda.mandorla.core.command.CommandRegistry;
import com.devlambda.mandorla.core.command.DefaultCommands;
import com.devlambda.mandorla.core.fs.FileEntry;
import com.devlambda.mandorla.core.panel.PanelListener.Change;
import com.devlambda.mandorla.core.panel.PanelModel;
import com.devlambda.mandorla.core.panel.Side;
import com.devlambda.mandorla.core.panel.Workspace;

import java.nio.file.FileSystem;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/// Marks in each panel what copying to the other one would bring up to date there: what is missing on the other
/// side or older there. Folders that exist on both sides are not looked into.
public final class CompareCommand {

   /// FAT drives store times in steps of two seconds.
   private static final Duration SAME_TIME = Duration.ofSeconds(2);

   private final Workspace workspace;
   private final Prompts prompts;
   /// What is being listed again before it can be compared; null when nothing is.
   private Folders waiting;

   private CompareCommand(Workspace workspace, Prompts prompts) {
      this.workspace = workspace;
      this.prompts = prompts;
   }

   public static void install(CommandRegistry registry, Workspace workspace, Prompts prompts) {
      CompareCommand command = new CompareCommand(workspace, prompts);
      registry.register(registry.find(DefaultCommands.COMPARE).orElseThrow()
            .implemented(w -> comparable(w.panel(Side.LEFT), w.panel(Side.RIGHT)), w -> command.start()));
      for (Side side : Side.values()) {
         workspace.panel(side).addListener(command::panelChanged);
      }
   }

   private void start() {
      workspace.panel(Side.LEFT).refresh();
      waiting = folders();
      workspace.panel(Side.RIGHT).refresh();
   }

   private void panelChanged(PanelModel panel, Change change) {
      PanelModel left = workspace.panel(Side.LEFT);
      PanelModel right = workspace.panel(Side.RIGHT);
      if (waiting == null || change != Change.MARKS || left.loading() || right.loading()) return;
      boolean sameFolders = waiting.equals(folders());
      waiting = null;
      if (sameFolders && comparable(left, right)) compare(left, right);
   }

   private void compare(PanelModel left, PanelModel right) {
      List<Path> fromLeft = toCopy(left, right);
      List<Path> fromRight = toCopy(right, left);
      left.setMarks(fromLeft);
      right.setMarks(fromRight);
      if (fromLeft.isEmpty() && fromRight.isEmpty()) {
         boolean unchecked = left.allEntries().stream()
               .anyMatch(FileEntry::directory);
         prompts.success(workspace.activeSide(), "No differences",
               unchecked ? "Folders inside were not compared" : "Both sides have the same files");
      } else if (left.markedEntries().isEmpty() && right.markedEntries().isEmpty()) {
         prompts.success(workspace.activeSide(), "Only hidden files differ", "Show them and compare again");
      }
   }

   private static List<Path> toCopy(PanelModel from, PanelModel to) {
      // By name as a path, because whether upper and lower case differ depends on the file system.
      FileSystem target = to.location().getFileSystem();
      Map<Path, FileEntry> others = to.allEntries().stream()
            .collect(Collectors.toMap(e -> target.getPath(e.name()), Function.identity(), (a, b) -> a));
      return from.allEntries().stream()
            .filter(e -> isWorthCopying(e, find(e.name(), target, others)))
            .map(FileEntry::path)
            .toList();
   }

   /// Null also for a name that the other side does not allow.
   private static FileEntry find(String name, FileSystem target, Map<Path, FileEntry> entries) {
      try {
         return entries.get(target.getPath(name));
      } catch (InvalidPathException e) {
         return null;
      }
   }

   /// Files of the same age but different size count on both sides: there is no telling which is the right one.
   private static boolean isWorthCopying(FileEntry entry, FileEntry other) {
      if (other == null || entry.directory() != other.directory()) return true;
      if (entry.directory()) return false;
      Instant time = entry.modified();
      Instant otherTime = other.modified();
      boolean sameTime = Duration.between(time, otherTime).abs().compareTo(SAME_TIME) <= 0;
      return sameTime ? entry.size() != other.size() : time.isAfter(otherTime);
   }

   private static boolean comparable(PanelModel left, PanelModel right) {
      return left.location() != null && right.location() != null && !left.location().equals(right.location())
            && left.error().isEmpty() && right.error().isEmpty();
   }

   private Folders folders() {
      return new Folders(workspace.panel(Side.LEFT).location(), workspace.panel(Side.RIGHT).location());
   }

   private record Folders(Path left, Path right) {
   }
}
