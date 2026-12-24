package com.devlambda.mandorla.core.operation;

import com.devlambda.mandorla.core.command.Command;
import com.devlambda.mandorla.core.command.CommandRegistry;
import com.devlambda.mandorla.core.command.DefaultCommands;
import com.devlambda.mandorla.core.fs.FileEntry;
import com.devlambda.mandorla.core.fs.FileOpener;
import com.devlambda.mandorla.core.fs.NioFileSource;
import com.devlambda.mandorla.core.panel.PanelModel;
import com.devlambda.mandorla.core.panel.Side;
import com.devlambda.mandorla.core.panel.Workspace;
import com.google.common.jimfs.Configuration;
import com.google.common.jimfs.Jimfs;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.file.FileSystem;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.Executor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/// Compares `C:\a` (active) with `C:\b`. Listings wait in `listings` until `finish` is called.
class CompareCommandTest {

   private static final Executor DIRECT = Runnable::run;

   private final FileSystem fs = Jimfs.newFileSystem(Configuration.windows().toBuilder()
         .setAttributeViews("basic", "dos").build());
   private final Deque<Runnable> listings = new ArrayDeque<>();
   private final List<String> messages = new ArrayList<>();
   private Workspace workspace;
   private Command compare;

   @BeforeEach
   void open() throws IOException {
      Files.createDirectories(fs.getPath("C:\\a"));
      Files.createDirectories(fs.getPath("C:\\b"));
      NioFileSource source = new NioFileSource(fs);
      workspace = new Workspace(new PanelModel(source, listings::add, DIRECT),
            new PanelModel(source, listings::add, DIRECT));
      Prompts prompts = (Prompts) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{Prompts.class},
            (proxy, method, arguments) -> record(method.getName(), arguments));
      FileOpener ignore = f -> { };
      CommandRegistry registry = DefaultCommands.create(ignore);
      CompareCommand.install(registry, workspace, prompts);
      compare = registry.find(DefaultCommands.COMPARE).orElseThrow();
      workspace.panel(Side.LEFT).navigate(fs.getPath("C:\\a"));
      workspace.panel(Side.RIGHT).navigate(fs.getPath("C:\\b"));
      finish();
   }

   @Test
   void marksWhatIsMissingOrOlderOnTheOtherSide() throws IOException {
      file("C:\\a\\only-a", 1, 100);
      file("C:\\b\\only-b", 1, 100);
      file("C:\\a\\Newer-A", 1, 200);
      file("C:\\b\\newer-a", 1, 100);
      file("C:\\a\\newer-b", 1, 100);
      file("C:\\b\\newer-b", 5, 103);
      file("C:\\a\\rounded", 1, 101);
      file("C:\\b\\rounded", 1, 100);
      file("C:\\a\\unclear", 1, 100);
      file("C:\\b\\unclear", 2, 100);
      Files.createDirectories(fs.getPath("C:\\a\\both"));
      Files.createDirectories(fs.getPath("C:\\b\\both"));
      Files.createDirectories(fs.getPath("C:\\b\\folder-b"));

      compare.run(workspace);
      assertEquals(List.of(), marks(Side.LEFT));
      finish();
      assertEquals(List.of("Newer-A", "only-a", "unclear"), marks(Side.LEFT));
      assertEquals(List.of("folder-b", "newer-b", "only-b", "unclear"), marks(Side.RIGHT));
      assertEquals(List.of(), messages);

      workspace.active().clearMarks();
      workspace.active().refresh();
      finish();
      assertEquals(List.of(), marks(Side.LEFT), "compared again without being asked");
   }

   @Test
   void saysSoWhenThereIsNothingToMark() throws IOException {
      file("C:\\a\\same", 1, 100);
      file("C:\\b\\same", 1, 100);
      compare.run(workspace);
      finish();
      assertEquals(List.of("No differences"), messages);

      file("C:\\a\\secret", 1, 100);
      Files.setAttribute(fs.getPath("C:\\a\\secret"), "dos:hidden", true);
      compare.run(workspace);
      finish();
      assertEquals(List.of("No differences", "Only hidden files differ"), messages);
   }

   @Test
   void givesUpWhenAPanelMovesOnMeanwhile() throws IOException {
      file("C:\\a\\only-a", 1, 100);
      compare.run(workspace);
      workspace.panel(Side.RIGHT).navigate(fs.getPath("C:\\"));
      finish();
      assertEquals(List.of(), marks(Side.LEFT));
      assertTrue(compare.isEnabled(workspace));
      workspace.panel(Side.RIGHT).navigate(fs.getPath("C:\\a"));
      finish();
      assertFalse(compare.isEnabled(workspace), "a folder cannot be compared with itself");
   }

   private Object record(String method, Object[] arguments) {
      assertEquals("success", method);
      messages.add((String) arguments[1]);
      return null;
   }

   private void finish() {
      while (!listings.isEmpty()) {
         listings.remove().run();
      }
   }

   private void file(String path, int size, int second) throws IOException {
      Path file = Files.write(fs.getPath(path), new byte[size]);
      Files.setLastModifiedTime(file, FileTime.fromMillis(second * 1000L));
   }

   private List<String> marks(Side side) {
      return workspace.panel(side).markedEntries().stream()
            .map(FileEntry::name)
            .toList();
   }
}
