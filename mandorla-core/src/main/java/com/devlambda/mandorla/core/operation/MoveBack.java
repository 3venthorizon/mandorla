package com.devlambda.mandorla.core.operation;

import com.devlambda.mandorla.core.operation.Step.Changed;
import com.devlambda.mandorla.core.operation.Step.Copied;
import com.devlambda.mandorla.core.operation.Step.Created;
import com.devlambda.mandorla.core.operation.Step.Emptying;
import com.devlambda.mandorla.core.operation.Step.Flagged;
import com.devlambda.mandorla.core.operation.Step.Moved;
import com.devlambda.mandorla.core.operation.Step.Removed;
import com.devlambda.mandorla.core.operation.Step.Retimed;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.List;

/// Undoes a move, a rename, a new folder or a change of attributes or properties. Nothing that is now at an old
/// place is replaced, and nothing that was added later is removed: both are reported instead.
final class MoveBack {

   private final Job job;
   private final List<Step> steps;
   private final Transfer transfer;
   private final AttributeChanger attributes;

   MoveBack(Job job, AttributeChanger attributes) {
      this.job = job;
      this.steps = job.original().steps();
      this.attributes = attributes;
      this.transfer = new Transfer(job, c -> Decision.CANCEL);
   }

   /// Takes each step off the list once it is dealt with, so that a cancelled undo can be continued.
   void run() {
      long bytes = steps.stream()
            .mapToLong(MoveBack::bytes)
            .sum();
      job.addTotal(steps.size() + bytes);
      while (!steps.isEmpty()) {
         job.checkCancelled();
         revert(steps.getLast());
         steps.removeLast();
         job.advance(1);
      }
   }

   private static long bytes(Step step) {
      return step instanceof Moved moved ? moved.copied() : 0;
   }

   private void revert(Step step) {
      switch (step) {
         case Moved moved -> attempt(moved.to(), () -> back(moved));
         case Created created -> attempt(created.folder(), () -> remove(created.folder()));
         case Emptying folder -> attempt(folder.folder(), () -> restoreAttributes(folder));
         case Changed changed -> attempt(changed.path(), () -> attributes.restore(changed));
         case Flagged flagged -> attempt(flagged.path(), () -> PropertyChanger.restore(flagged));
         case Retimed retimed -> attempt(retimed.path(), () -> PropertyChanger.restore(retimed));
         case Removed removed -> attempt(removed.folder(), () -> restore(removed.folder()));
         case Copied copied -> throw new IllegalStateException("Not a move: " + copied);
      }
   }

   private void attempt(Path path, Action action) {
      try {
         action.run();
      } catch (IOException | InvalidPathException e) {
         job.checkCancelled();
         job.fail(path, e);
      }
   }

   private void back(Moved moved) throws IOException {
      requireParent(moved.from());
      transfer.moveExactly(moved.to(), moved.from());
      if (moved.replaced()) throw new IOException("Moved back, but the file it had replaced cannot be brought back");
   }

   private static void remove(Path folder) throws IOException {
      if (!Files.exists(folder, LinkOption.NOFOLLOW_LINKS)) return;
      if (!Deletion.isRealFolder(folder) || !Deletion.children(folder).isEmpty()) {
         throw new IOException("Kept, because it is not empty");
      }
      Deletion.remove(folder);
   }

   private static void restore(Path folder) throws IOException {
      requireParent(folder);
      if (!Files.isDirectory(folder, LinkOption.NOFOLLOW_LINKS)) Files.createDirectory(folder);
   }

   private static void restoreAttributes(Emptying folder) {
      if (Files.isDirectory(folder.folder(), LinkOption.NOFOLLOW_LINKS)) {
         Transfer.copyAttributes(folder.twin(), folder.attributes(), folder.folder());
      }
   }

   private static void requireParent(Path path) throws IOException {
      if (!Files.isDirectory(path.getParent())) throw new IOException("The folder it came from no longer exists");
   }

   @FunctionalInterface
   private interface Action {

      void run() throws IOException;
   }
}
