package com.devlambda.mandorla.core.operation;

import com.devlambda.mandorla.core.fs.DosFlag;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributeView;
import java.nio.file.attribute.FileTime;
import java.time.Instant;

/// Changes a DOS flag or the modified time of the sources of one job, and takes such changes back.
final class PropertyChanger {

   private static final String CHANGED_AGAIN = "Kept, because it was changed again";

   private final Job job;

   PropertyChanger(Job job) {
      this.job = job;
   }

   void run() {
      job.addTotal(job.sources().size());
      for (Path path : job.sources()) {
         job.checkCancelled();
         try {
            change(path);
         } catch (IOException | UnsupportedOperationException e) {
            job.fail(path, e instanceof IOException io ? io : new IOException("Not possible on this drive", e));
         }
         job.advance(1);
      }
   }

   private void change(Path path) throws IOException {
      switch (job.property()) {
         case PropertyChange.Flag(DosFlag flag, boolean on) -> {
            if (flagged(path, flag) == on) return;
            setFlag(path, flag, on);
            job.steps().add(new Step.Flagged(path, flag, on));
         }
         case PropertyChange.Modified(Instant time) -> {
            FileTime before = modified(path);
            setModified(path, FileTime.from(time));
            FileTime after = modified(path);
            if (!after.equals(before)) job.steps().add(new Step.Retimed(path, before, after));
         }
      }
   }

   static void restore(Step.Flagged step) throws IOException {
      if (flagged(step.path(), step.flag()) != step.on()) throw new IOException(CHANGED_AGAIN);
      setFlag(step.path(), step.flag(), !step.on());
   }

   static void restore(Step.Retimed step) throws IOException {
      if (!modified(step.path()).equals(step.after())) throw new IOException(CHANGED_AGAIN);
      setModified(step.path(), step.before());
   }

   private static boolean flagged(Path path, DosFlag flag) throws IOException {
      return Boolean.TRUE.equals(Files.getAttribute(path, flag.attribute(), LinkOption.NOFOLLOW_LINKS));
   }

   private static void setFlag(Path path, DosFlag flag, boolean on) throws IOException {
      Files.setAttribute(path, flag.attribute(), on, LinkOption.NOFOLLOW_LINKS);
   }

   private static FileTime modified(Path path) throws IOException {
      return Files.getLastModifiedTime(path, LinkOption.NOFOLLOW_LINKS);
   }

   /// Of a link, its own time, as the panel shows that.
   private static void setModified(Path path, FileTime time) throws IOException {
      Files.getFileAttributeView(path, BasicFileAttributeView.class, LinkOption.NOFOLLOW_LINKS)
            .setTimes(time, null, null);
   }
}
