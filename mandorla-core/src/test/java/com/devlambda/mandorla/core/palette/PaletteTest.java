package com.devlambda.mandorla.core.palette;

import com.devlambda.mandorla.core.command.CommandRegistry;
import com.devlambda.mandorla.core.command.DefaultCommands;
import com.devlambda.mandorla.core.fs.FileOpener;
import com.devlambda.mandorla.core.fs.NioFileSource;
import com.devlambda.mandorla.core.panel.PanelModel;
import com.devlambda.mandorla.core.panel.Places;
import com.devlambda.mandorla.core.panel.Workspace;
import com.google.common.jimfs.Configuration;
import com.google.common.jimfs.Jimfs;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.FileSystem;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.Executor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PaletteTest {

   private static final Executor DIRECT = Runnable::run;

   private Workspace workspace;
   private CommandItems commands;
   private Places places;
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
      FileOpener ignore = f -> { };
      CommandRegistry registry = DefaultCommands.create(ignore);
      commands = new CommandItems(registry, workspace);
      places = new Places(workspace);
      DefaultCommands.install(registry, places);
      palette = new Palette(List.of(FolderItems.favourites(places, workspace), commands,
            FolderItems.recent(places, workspace), new FileItems(workspace)));
      workspace.active().navigate(fs.getPath("/p"));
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

   @Test
   void findsFoldersFromAnywhere() {
      PanelModel panel = workspace.active();
      Path start = panel.location();
      run("favourite");
      panel.navigate(start.resolve("reports"));
      assertEquals(List.of("p", "Add or remove favourite"), labels("").subList(0, 2));
      run("p");
      assertEquals(start, panel.location());
      assertFalse(labels("").contains("p"), "offers the folder that is already open");

      assertEquals("clock", palette.search("reports").getFirst().icon());
      assertTrue(
            palette.search("p reports").stream()
                  .anyMatch(i -> i.icon().equals("clock")), "parent not searched");
      run("favourite");
      assertEquals(List.of(), places.favourites());
   }

   @Test
   void foldersThatCannotBeOpenedAreForgotten() {
      PanelModel panel = workspace.active();
      Path start = panel.location();
      Path gone = start.resolve("gone");
      places.setRecent(List.of(gone, start));
      panel.refresh();
      assertEquals(List.of(gone, start), places.recent(), "listing a folder again counted as a visit");
      panel.navigate(gone);
      assertEquals(List.of(start), places.recent());
   }

   private void run(String query) {
      palette.search(query).getFirst().action().run();
   }

   private List<String> labels(String query) {
      return palette.search(query).stream()
            .map(PaletteItem::label)
            .toList();
   }
}
