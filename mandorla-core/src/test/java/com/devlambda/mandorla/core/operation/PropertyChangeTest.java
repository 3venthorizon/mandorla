package com.devlambda.mandorla.core.operation;

import com.devlambda.mandorla.core.command.DefaultCommands;
import com.devlambda.mandorla.core.fs.DosFlag;
import com.devlambda.mandorla.core.fs.FileOpener;
import com.devlambda.mandorla.core.fs.NioAttributeEditor;
import com.devlambda.mandorla.core.fs.NioFileSource;
import com.devlambda.mandorla.core.panel.PanelModel;
import com.devlambda.mandorla.core.panel.Side;
import com.devlambda.mandorla.core.panel.Workspace;
import com.google.common.jimfs.Configuration;
import com.google.common.jimfs.Jimfs;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.FileSystem;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Executor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PropertyChangeTest {

   private static final Executor DIRECT = Runnable::run;
   private static final FileTime OLD = FileTime.from(Instant.parse("2020-01-02T03:04:05Z"));
   private static final Instant NEW = Instant.parse("2026-12-12T14:37:00Z");

   private final FileSystem fs = Jimfs.newFileSystem(Configuration.windows().toBuilder()
         .setAttributeViews("basic", "dos", "owner").build());
   private final List<Job> jobs = new ArrayList<>();
   private final OperationService service = new OperationService(DIRECT, DIRECT, Path::toAbsolutePath,
         new NioAttributeEditor(), null);
   private final Path file = fs.getPath("C:\\a\\file.txt");
   private final Path other = fs.getPath("C:\\a\\other.txt");

   PropertyChangeTest() throws IOException {
      Files.createDirectories(file.getParent());
      Files.writeString(file, "one");
      Files.writeString(other, "two");
      Files.setLastModifiedTime(file, OLD);
      Files.setLastModifiedTime(other, OLD);
      service.onFinished(jobs::add);
   }

   @Test
   void aFlagIsSetAndUndone() throws IOException {
      start(Job.properties(Side.LEFT, List.of(file, other), new PropertyChange.Flag(DosFlag.READ_ONLY, true)));
      assertTrue(readOnly(file));
      assertTrue(readOnly(other));
      undo();
      assertFalse(readOnly(file));
      assertFalse(readOnly(other));
   }

   @Test
   void onlyWhatChangedIsUndone() throws IOException {
      Files.setAttribute(other, "dos:hidden", true);
      start(Job.properties(Side.LEFT, List.of(file, other), new PropertyChange.Flag(DosFlag.HIDDEN, true)));
      assertEquals(1, jobs.getLast().steps().size());
      undo();
      assertEquals(false, Files.getAttribute(file, "dos:hidden"));
      assertEquals(true, Files.getAttribute(other, "dos:hidden"));
   }

   @Test
   void theModifiedTimeIsSetAndUndone() throws IOException {
      start(Job.properties(Side.LEFT, List.of(file), new PropertyChange.Modified(NEW)));
      assertEquals(NEW, Files.getLastModifiedTime(file).toInstant());
      undo();
      assertEquals(OLD, Files.getLastModifiedTime(file));
   }

   @Test
   void aLaterChangeIsKept() throws IOException {
      start(Job.properties(Side.LEFT, List.of(file), new PropertyChange.Modified(NEW)));
      FileTime later = FileTime.from(Instant.parse("2027-01-01T00:00:00Z"));
      Files.setLastModifiedTime(file, later);
      service.start(Job.undo(Side.LEFT, jobs.getLast(), Set.of()));
      assertEquals("Kept, because it was changed again", jobs.getLast().failures().getFirst().reason());
      assertEquals(later, Files.getLastModifiedTime(file));
   }

   @Test
   void theMarkedFilesStayMarked() {
      Workspace workspace = new Workspace(new PanelModel(new NioFileSource(fs), DIRECT, DIRECT),
            new PanelModel(new NioFileSource(fs), DIRECT, DIRECT));
      FileOpener ignore = f -> { };
      OperationCommands.install(DefaultCommands.create(ignore), service, null, workspace);
      PanelModel panel = workspace.panel(Side.LEFT);
      panel.navigate(file.getParent());
      panel.markAll();
      start(Job.properties(Side.LEFT, List.of(file, other), new PropertyChange.Flag(DosFlag.ARCHIVE, false)));
      assertEquals(2, panel.markedEntries().size());
   }

   private void start(Job job) {
      service.start(job);
      assertTrue(jobs.getLast().succeeded(), jobs.getLast().failures().toString());
   }

   private void undo() {
      start(Job.undo(Side.LEFT, jobs.getLast(), Set.of()));
   }

   private static boolean readOnly(Path path) throws IOException {
      return (boolean) Files.getAttribute(path, "dos:readonly");
   }
}
