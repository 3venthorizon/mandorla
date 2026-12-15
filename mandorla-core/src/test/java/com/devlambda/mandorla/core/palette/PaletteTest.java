package com.devlambda.mandorla.core.palette;

import com.devlambda.mandorla.core.command.CommandRegistry;
import com.devlambda.mandorla.core.command.DefaultCommands;
import com.devlambda.mandorla.core.fs.FileOpener;
import com.devlambda.mandorla.core.fs.NioFileSource;
import com.devlambda.mandorla.core.panel.PanelModel;
import com.devlambda.mandorla.core.panel.Workspace;
import com.google.common.jimfs.Configuration;
import com.google.common.jimfs.Jimfs;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.FileSystem;
import java.nio.file.Files;
import java.util.List;
import java.util.concurrent.Executor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PaletteTest {

   private static final Executor DIRECT = Runnable::run;

   private Workspace workspace;
   private CommandItems commands;
   private Palette palette;

   @BeforeEach
   void open() throws IOException {
      FileSystem fs = Jimfs.newFileSystem(Configuration.unix());
      Files.createDirectories(fs.getPath("/p/reports"));
      for (String name : List.of("readme.md", "Invoice 2024.pdf", "PanelModel.java")) {
         Files.createFile(fs.getPath("/p", name));
      }
      NioFileSource source = new NioFileSource(fs);
      workspace = new Workspace(new PanelModel(source, DIRECT, DIRECT), new PanelModel(source, DIRECT, DIRECT));
      workspace.active().navigate(fs.getPath("/p"));
      FileOpener ignore = f -> { };
      CommandRegistry registry = DefaultCommands.create(ignore);
      commands = new CommandItems(registry, workspace);
      palette = new Palette(List.of(commands, new FileItems(workspace)));
   }

   @Test
   void matchesAreRanked() {
      assertEquals(Match.EXACT, Match.of("rename", "Rename"));
      assertEquals(Match.START, Match.of(" New f ", "New folder"));
      assertEquals(Match.WORD_START, Match.of("model", "PanelModel.java"));
      assertEquals(Match.WORD_START, Match.of("fold new", "New folder"));
      assertEquals(Match.INITIALS, Match.of("nf", "New folder"));
      assertEquals(Match.INSIDE, Match.of("older", "New folder"));
      assertEquals(Match.SCATTERED, Match.of("rnm", "Rename"));
      assertEquals(Match.NONE, Match.of("ew", "Rename"));
      assertEquals(Match.NONE, Match.of("new x", "New folder"));
      assertEquals(Match.NONE, Match.of("much longer than it", "x"));
   }

   @Test
   void commandsComeBeforeEquallyGoodFiles() {
      assertEquals(List.of("Refresh", "reports", "readme.md"), labels("re").subList(0, 3));
      assertEquals("Invoice 2024.pdf", labels("2024").getFirst());
   }

   @Test
   void offersOnlyWhatCanRun() {
      List<String> all = labels("");
      assertTrue(all.contains("Mark all"));
      assertFalse(all.contains("Back"), "nowhere to go back to");
      assertFalse(all.contains("Compare folders"), "not implemented yet");
      assertFalse(all.contains("Command palette"));
      assertFalse(all.contains("readme.md"));
   }

   @Test
   void remembersWhatRan() {
      run("mark all");
      run("refresh");
      run("mark all");
      assertEquals(List.of(DefaultCommands.MARK_ALL, DefaultCommands.REFRESH), commands.recent());
      assertEquals(List.of("Mark all", "Refresh", "Switch panel"), labels("").subList(0, 3));
      commands.setRecent(List.of("gone.command", DefaultCommands.UP));
      assertEquals("Up one folder", labels("").getFirst());
   }

   @Test
   void choosingAFilePutsTheCursorOnIt() {
      run("readme");
      assertEquals("readme.md", workspace.active().cursorEntry().orElseThrow().name());
      assertEquals(List.of(), commands.recent());
   }

   private void run(String query) {
      palette.search(query).getFirst().action().run();
   }

   private List<String> labels(String query) {
      return palette.search(query).stream().map(PaletteItem::label).toList();
   }
}
