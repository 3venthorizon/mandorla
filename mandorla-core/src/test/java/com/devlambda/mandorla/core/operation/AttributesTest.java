package com.devlambda.mandorla.core.operation;

import com.devlambda.mandorla.core.fs.AttributeEditor;
import com.devlambda.mandorla.core.fs.UnixAttributes;
import com.devlambda.mandorla.core.panel.Side;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AttributesTest {

   private static final Path SCRIPT = Path.of("www", "deploy.sh");
   private static final Path SHARED = Path.of("www", "shared");

   private final Files files = new Files();
   private final List<Job> jobs = new ArrayList<>();
   private final Trash noTrash = p -> { };
   private final OperationService service = new OperationService(Runnable::run, Runnable::run, noTrash, files, null);

   AttributesTest() {
      files.put(SCRIPT, new UnixAttributes(0640, "amy", "users"));
      files.put(SHARED, new UnixAttributes(02775, "amy", "www"));
      service.onFinished(jobs::add);
   }

   @Test
   void bitsThatWereNotChosenStayDifferent() {
      change(new AttributeChange(0100, 0004, Optional.empty(), Optional.empty()));
      assertEquals("740 amy users", files.show(SCRIPT));
      assertEquals("2771 amy www", files.show(SHARED));
      undo();
      assertEquals("640 amy users", files.show(SCRIPT));
      assertEquals("2775 amy www", files.show(SHARED));
   }

   @Test
   void aRefusalForOneFileIsReportedAndTheRestIsChanged() {
      files.refused = Set.of(SCRIPT);
      change(new AttributeChange(0, 0, Optional.of("zoe"), Optional.of("staff")));
      assertEquals(List.of(new Job.Failure(SCRIPT, "refused")), jobs.getLast().failures());
      assertEquals("640 amy staff", files.show(SCRIPT));
      files.refused = Set.of();
      undo();
      assertEquals("640 amy users", files.show(SCRIPT));
      assertEquals("2775 amy www", files.show(SHARED));
   }

   @Test
   void undoLeavesAloneWhatWasChangedAgain() {
      change(new AttributeChange(0007, 0, Optional.empty(), Optional.empty()));
      files.put(SCRIPT, new UnixAttributes(0600, "amy", "users"));
      service.start(Job.undo(Side.LEFT, jobs.getLast(), Set.of()));
      assertEquals(1, jobs.getLast().failures().size());
      assertEquals("600 amy users", files.show(SCRIPT));
      assertEquals("2775 amy www", files.show(SHARED));
   }

   private void change(AttributeChange change) {
      service.start(Job.attributes(Side.LEFT, List.of(SCRIPT, SHARED), change));
   }

   private void undo() {
      service.start(Job.undo(Side.LEFT, jobs.getLast(), Set.of()));
      assertTrue(jobs.getLast().succeeded(), jobs.getLast().failures().toString());
      assertEquals(Path.of("www"), jobs.getLast().target());
   }

   /// Clears setuid and setgid when the owner or group changes, as Linux does.
   private static final class Files implements AttributeEditor {

      private final Map<Path, UnixAttributes> all = new HashMap<>();
      private Set<Path> refused = Set.of();

      void put(Path path, UnixAttributes attributes) {
         all.put(path, attributes);
      }

      String show(Path path) {
         UnixAttributes a = all.get(path);
         return a.octal() + " " + a.owner() + " " + a.group();
      }

      @Override
      public UnixAttributes read(Path path) {
         return all.get(path);
      }

      @Override
      public void setMode(Path path, int mode) {
         put(path, new UnixAttributes(mode, read(path).owner(), read(path).group()));
      }

      @Override
      public void setOwner(Path path, String owner) throws IOException {
         if (refused.contains(path)) {
            throw new IOException("refused");
         }
         put(path, new UnixAttributes(read(path).mode() & 01777, owner, read(path).group()));
      }

      @Override
      public void setGroup(Path path, String group) {
         put(path, new UnixAttributes(read(path).mode() & 01777, read(path).owner(), group));
      }
   }
}
