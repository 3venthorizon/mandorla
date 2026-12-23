package com.devlambda.mandorla.core.tools;

import com.devlambda.mandorla.core.command.Command;
import com.devlambda.mandorla.core.command.CommandRegistry;
import com.devlambda.mandorla.core.command.DefaultCommands;
import com.devlambda.mandorla.core.fs.Archives;
import com.devlambda.mandorla.core.fs.FakeArchives;
import com.devlambda.mandorla.core.fs.FileOpener;
import com.devlambda.mandorla.core.fs.FileSources;
import com.devlambda.mandorla.core.fs.NioFileSource;
import com.devlambda.mandorla.core.fs.UnixAttributes;
import com.devlambda.mandorla.core.operation.AttributeChange;
import com.devlambda.mandorla.core.operation.Conflict;
import com.devlambda.mandorla.core.operation.Decision;
import com.devlambda.mandorla.core.operation.Prompts;
import com.devlambda.mandorla.core.panel.PanelModel;
import com.devlambda.mandorla.core.panel.Side;
import com.devlambda.mandorla.core.panel.Workspace;
import com.google.common.jimfs.Configuration;
import com.google.common.jimfs.Jimfs;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.FileSystem;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Consumer;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ToolCommandsTest {

   private static final Executor DIRECT = Runnable::run;

   private final FileSystem fs = Jimfs.newFileSystem(Configuration.unix());
   private final RecordingTools tools = new RecordingTools();
   private final Notices notices = new Notices();
   private Workspace workspace;
   private Command open;
   private Command edit;
   private Command terminal;

   @BeforeEach
   void setUp() throws IOException {
      Files.createDirectories(fs.getPath("/p/folder"));
      for (int i = 10; i < 31; i++) {
         Files.createFile(fs.getPath("/p/f" + i));
      }
      NioFileSource source = new NioFileSource(fs);
      workspace = new Workspace(new PanelModel(source, DIRECT, DIRECT), new PanelModel(source, DIRECT, DIRECT));
      CommandRegistry registry = DefaultCommands.create(
            ToolCommands.opener(workspace, tools, Archives.NONE, notices, DIRECT, DIRECT));
      open = registry.find(DefaultCommands.OPEN).orElseThrow();
      ToolCommands.install(registry, tools, Archives.NONE, notices, DIRECT, DIRECT);
      edit = registry.find(DefaultCommands.EDIT).orElseThrow();
      terminal = registry.find(DefaultCommands.TERMINAL).orElseThrow();
   }

   @Test
   void editsTheMarkedFilesButNoFolders() {
      assertFalse(edit.isEnabled(workspace));
      PanelModel panel = workspace.active();
      panel.navigate(fs.getPath("/p"));
      assertFalse(edit.isEnabled(workspace), "the cursor is on a folder");
      panel.setCursor(1);
      edit.run(workspace);
      assertEquals(List.of("/p/f10"), tools.started);
      panel.extendMarks(2);
      panel.toggleMark(0);
      edit.run(workspace);
      assertEquals(List.of("/p/f10", "/p/f10", "/p/f11"), tools.started);

      panel.markAll();
      assertTrue(edit.run(workspace));
      assertEquals(3, tools.started.size());
      assertEquals(List.of("Too many files"), notices.titles);
   }

   @Test
   void opensTheFileAtTheCursorAndReportsFailure() {
      PanelModel panel = workspace.active();
      panel.navigate(fs.getPath("/p"));
      panel.setCursor(1);
      open.run(workspace);
      assertEquals(List.of("open /p/f10"), tools.started);
      tools.broken = true;
      open.run(workspace);
      assertEquals(List.of("Could not be opened"), notices.titles);
      panel.setCursor(0);
      open.run(workspace);
      assertEquals(fs.getPath("/p/folder"), panel.location());
   }

   @Test
   void opensATerminalInTheActivePanelAndReportsFailure() {
      assertFalse(terminal.isEnabled(workspace));
      workspace.active().navigate(fs.getPath("/p/folder"));
      terminal.run(workspace);
      assertEquals(List.of("/p/folder"), tools.started);
      tools.broken = true;
      terminal.run(workspace);
      assertEquals(List.of("The terminal did not start"), notices.titles);
   }

   @Test
   void archivesAreGoneIntoAndTheirFilesOpenedFromACopy() throws IOException {
      Path zip = Files.createFile(fs.getPath("/p/photos.zip"));
      FileSources sources = new FileSources(new NioFileSource(fs));
      FakeArchives archives = new FakeArchives(sources, zip);
      Files.writeString(archives.inside.getPath("/kyoto.jpg"), "jpg");
      PanelModel panel = new PanelModel(sources, archives, DIRECT, DIRECT, Clock.systemUTC());
      Workspace inArchives = new Workspace(panel, new PanelModel(sources, DIRECT, DIRECT));
      CommandRegistry registry = DefaultCommands.create(
            ToolCommands.opener(inArchives, tools, archives, notices, DIRECT, DIRECT));
      ToolCommands.install(registry, tools, archives, notices, DIRECT, DIRECT);
      Command enter = registry.find(DefaultCommands.OPEN).orElseThrow();

      panel.navigate(fs.getPath("/p"));
      panel.setCursor(zip);
      enter.run(inArchives);
      assertEquals(archives.root(), panel.location());
      assertTrue(tools.started.isEmpty());
      assertFalse(registry.find(DefaultCommands.EDIT).orElseThrow().isEnabled(inArchives));
      assertFalse(registry.find(DefaultCommands.TERMINAL).orElseThrow().isEnabled(inArchives));

      panel.setCursor(archives.inside.getPath("/kyoto.jpg"));
      enter.run(inArchives);
      assertEquals(List.of("open /p/extracted-kyoto.jpg"), tools.started);
      assertEquals("jpg", Files.readString(fs.getPath("/p/extracted-kyoto.jpg")));

      panel.up();
      assertEquals(fs.getPath("/p"), panel.location());
      assertEquals("photos.zip", panel.cursorEntry().orElseThrow().name());
      registry.find(DefaultCommands.OPEN_WITH_PROGRAM).orElseThrow().run(inArchives);
      assertEquals("open /p/photos.zip", tools.started.getLast());
   }

   @Test
   void lookingInsideSomethingElseSaysWhyItCannot() {
      PanelModel panel = workspace.active();
      panel.navigate(fs.getPath("/p"));
      panel.setCursor(1);
      FileOpener nothing = file -> { };
      CommandRegistry registry = DefaultCommands.create(nothing);
      ToolCommands.install(registry, tools, Archives.NONE, notices, DIRECT, DIRECT);
      registry.find(DefaultCommands.LOOK_INSIDE).orElseThrow().run(workspace);
      assertEquals(List.of("Could not open the archive"), notices.titles);
      assertEquals(fs.getPath("/p"), panel.location());
   }

   private static final class RecordingTools implements Tools {

      private final List<String> started = new ArrayList<>();
      private boolean broken;

      @Override
      public void open(Path file) throws IOException {
         if (broken) throw new IOException("no program");
         started.add("open " + file);
      }

      @Override
      public void edit(List<Path> files) {
         files.forEach(f -> started.add(f.toString()));
      }

      @Override
      public void openTerminal(Path folder) throws IOException {
         if (broken) throw new IOException("no terminal");
         started.add(folder.toString());
      }
   }

   private static final class Notices implements Prompts {

      private final List<String> titles = new ArrayList<>();

      @Override
      public void permissions(Side side, String title, List<UnixAttributes> current,
            Consumer<AttributeChange> accepted) {
         throw new AssertionError(title);
      }

      @Override
      public void modified(Side side, String title, Instant current, Consumer<Instant> accepted) {
         throw new AssertionError(title);
      }

      @Override
      public void success(Side side, String title, String detail) {
         titles.add(title);
      }

      @Override
      public void notice(Side side, String title, String detail) {
         titles.add(title);
      }

      @Override
      public void name(Side side, String title, String initial, Function<String, Optional<String>> problem,
            Consumer<String> accepted) {
         throw new AssertionError(title);
      }

      @Override
      public void confirm(Side side, String question, String detail, String action, Runnable accepted) {
         throw new AssertionError(question);
      }

      @Override
      public void confirmPermanent(Side side, String question, String detail, String action, Runnable accepted) {
         throw new AssertionError(question);
      }

      @Override
      public void conflict(Side side, Conflict conflict, CompletableFuture<Decision> answer) {
         throw new AssertionError(conflict);
      }
   }
}
