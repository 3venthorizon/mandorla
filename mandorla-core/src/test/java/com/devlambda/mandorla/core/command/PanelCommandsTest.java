package com.devlambda.mandorla.core.command;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.FileSystem;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devlambda.mandorla.core.fs.DirectoryService;
import com.devlambda.mandorla.core.panel.PanelState;
import com.devlambda.mandorla.core.panel.Workspace;
import com.devlambda.mandorla.core.panel.Workspace.Side;
import com.google.common.jimfs.Configuration;
import com.google.common.jimfs.Jimfs;

class PanelCommandsTest {

   private final CommandRegistry registry = new CommandRegistry();
   private final List<Path> opened = new ArrayList<>();

   private FileSystem fileSystem;
   private Path root;
   private Workspace workspace;
   private String patternAnswer;

   @BeforeEach
   void setUp() throws IOException {
      fileSystem = Jimfs.newFileSystem(Configuration.unix());
      root = fileSystem.getPath("/work");
      Files.createDirectories(root.resolve("folder"));
      Files.writeString(root.resolve("notes.txt"), "x");
      Files.writeString(root.resolve("readme.md"), "x");
      Files.writeString(root.resolve(".hidden"), "x");

      workspace = new Workspace(newPanel(), newPanel());
      workspace.left().navigate(root);
      workspace.right().navigate(root);
      PanelCommands.register(registry, workspace, opened::add, title -> Optional.ofNullable(patternAnswer));
   }

   @AfterEach
   void tearDown() throws IOException {
      fileSystem.close();
   }

   @Test
   void leftPanelStartsActive() {
      assertEquals(Side.LEFT, workspace.activeSide());
      assertEquals(workspace.left(), workspace.active());
      assertEquals(workspace.right(), workspace.inactive());
   }

   @Test
   void tabSwitchesActivePanelAndNotifiesListeners() {
      List<Side> notified = new ArrayList<>();
      workspace.addActiveListener(notified::add);

      run("Tab");
      run("Tab");

      assertEquals(List.of(Side.RIGHT, Side.LEFT), notified);
      assertEquals(Side.LEFT, workspace.activeSide());
   }

   @Test
   void enterOpensDirectoryInActivePanelOnly() {
      workspace.left().setCursor(root.resolve("folder"));

      run("Enter");

      assertEquals(Optional.of(root.resolve("folder")), workspace.left().location());
      assertEquals(Optional.of(root), workspace.right().location());
      assertTrue(opened.isEmpty());
   }

   @Test
   void enterOnFileHandsItToTheOpener() {
      workspace.left().setCursor(root.resolve("notes.txt"));

      run("Enter");

      assertEquals(List.of(root.resolve("notes.txt")), opened);
      assertEquals(Optional.of(root), workspace.left().location());
   }

   @Test
   void backspaceGoesUpAndIsDisabledAtTheRoot() {
      workspace.left().navigate(root.resolve("folder"));

      run("Backspace");
      assertEquals(Optional.of(root), workspace.left().location());

      workspace.left().navigate(fileSystem.getPath("/"));
      assertFalse(registry.find(KeyBinding.parse("Backspace")).orElseThrow().isEnabled());
   }

   @Test
   void backAndForwardAreDisabledWithoutHistory() {
      assertFalse(registry.find("panel.back").orElseThrow().isEnabled());
      assertFalse(registry.find("panel.forward").orElseThrow().isEnabled());

      workspace.left().navigate(root.resolve("folder"));
      assertTrue(registry.find("panel.back").orElseThrow().isEnabled());

      run("Alt+Left");
      assertEquals(Optional.of(root), workspace.left().location());
      assertTrue(registry.find("panel.forward").orElseThrow().isEnabled());

      run("Alt+Right");
      assertEquals(Optional.of(root.resolve("folder")), workspace.left().location());
   }

   @Test
   void toggleHiddenAffectsOnlyTheActivePanel() {
      run("Mod+Period");

      assertTrue(workspace.left().showHidden());
      assertFalse(workspace.right().showHidden());

      run("Mod+Period");
      assertFalse(workspace.left().showHidden());
   }

   @Test
   void insertMarksTheCursorEntryAndMovesDown() {
      workspace.left().setCursor(root.resolve("folder"));

      run("Insert");

      assertEquals(Set.of(root.resolve("folder")), workspace.left().marked());
      assertEquals(Optional.of(root.resolve("notes.txt")), workspace.left().cursor());
      assertTrue(workspace.right().marked().isEmpty());
   }

   @Test
   void spaceBehavesLikeInsert() {
      workspace.left().setCursor(root.resolve("notes.txt"));

      run("Space");

      assertEquals(Set.of(root.resolve("notes.txt")), workspace.left().marked());
   }

   @Test
   void markAllAndClear() {
      run("Mod+A");
      assertEquals(3, workspace.left().marked().size());

      run("Mod+Shift+A");
      assertTrue(workspace.left().marked().isEmpty());
   }

   @Test
   void invertMarksFilesOnly() {
      workspace.left().toggleMark(root.resolve("folder"));

      run("Multiply");

      assertEquals(Set.of(root.resolve("folder"), root.resolve("notes.txt"), root.resolve("readme.md")),
            workspace.left().marked());
   }

   @Test
   void patternPromptMarksAndUnmarksMatchingFiles() {
      patternAnswer = "*.txt";
      run("Add");
      assertEquals(Set.of(root.resolve("notes.txt")), workspace.left().marked());

      patternAnswer = "*.md";
      run("Add");
      assertEquals(Set.of(root.resolve("notes.txt"), root.resolve("readme.md")), workspace.left().marked());

      patternAnswer = "NOTES.*";
      run("Subtract");
      assertEquals(Set.of(root.resolve("readme.md")), workspace.left().marked());
   }

   @Test
   void cancelledPatternPromptChangesNothing() {
      patternAnswer = null;

      run("Add");

      assertTrue(workspace.left().marked().isEmpty());
   }

   private PanelState newPanel() {
      return new PanelState(new DirectoryService(), Runnable::run, Runnable::run);
   }

   private void run(String binding) {
      assertTrue(registry.find(KeyBinding.parse(binding)).orElseThrow().run(), binding + " did not run");
   }
}
