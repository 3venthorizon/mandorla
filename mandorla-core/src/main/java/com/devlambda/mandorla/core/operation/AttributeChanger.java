package com.devlambda.mandorla.core.operation;

import com.devlambda.mandorla.core.fs.AttributeEditor;
import com.devlambda.mandorla.core.fs.UnixAttributes;

import java.io.IOException;
import java.nio.file.Path;

/// Changes the Unix attributes of the sources of one job, and takes such changes back.
final class AttributeChanger {

   private final Job job;
   private final AttributeEditor editor;

   AttributeChanger(Job job, AttributeEditor editor) {
      this.job = job;
      this.editor = editor;
   }

   void run() {
      job.addTotal(job.sources().size());
      for (Path path : job.sources()) {
         job.checkCancelled();
         try {
            change(path, editor.read(path));
         } catch (IOException e) {
            job.fail(path, e);
         }
         job.advance(1);
      }
   }

   private void change(Path path, UnixAttributes before) throws IOException {
      AttributeChange change = job.change();
      try {
         apply(path, before, change.owner().orElse(before.owner()), change.group().orElse(before.group()));
         if (change.changesMode()) {
            editor.setMode(path, change.applyTo(before.mode()));
         }
      } finally {
         // Also after a failure, as a part may have been changed.
         UnixAttributes after = editor.read(path);
         if (!after.equals(before)) {
            job.steps().add(new Step.Changed(path, before, after));
         }
      }
   }

   void restore(Step.Changed step) throws IOException {
      UnixAttributes now = editor.read(step.path());
      if (!now.equals(step.after())) {
         throw new IOException("Kept, because its permissions were changed again");
      }
      apply(step.path(), now, step.before().owner(), step.before().group());
      editor.setMode(step.path(), step.before().mode());
   }

   /// To be followed by the mode: changing the owner or group clears the setuid and setgid bits.
   private void apply(Path path, UnixAttributes now, String owner, String group) throws IOException {
      if (!group.equals(now.group())) {
         editor.setGroup(path, group);
      }
      if (!owner.equals(now.owner())) {
         editor.setOwner(path, owner);
      }
   }
}
