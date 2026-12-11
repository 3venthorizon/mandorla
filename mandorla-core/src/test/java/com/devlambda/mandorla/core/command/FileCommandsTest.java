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

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devlambda.mandorla.core.fs.DirectoryService;
import com.devlambda.mandorla.core.fs.FsEntry;
import com.devlambda.mandorla.core.operation.Operation;
import com.devlambda.mandorla.core.panel.PanelState;
import com.devlambda.mandorla.core.panel.Workspace;
import com.google.common.jimfs.Configuration;
import com.google.common.jimfs.Jimfs;

class FileCommandsTest {

   private final CommandRegistry registry = new CommandRegistry();
   private final FakeHost host = new FakeHost();

   private FileSystem fileSystem;
   private Path left;
   private Path right;
   private Workspace workspace;

   @BeforeEach
   void setUp() throws IOException {
      fileSystem = Jimfs.newFileSystem(Configuration.unix());
      left = Files.createDirectories(fileSystem.getPath("/left"));
      right = Files.createDirectories(fileSystem.getPath("/right"));
      Files.writeString(left.resolve("a.txt"), "a");
      Files.writeString(left.resolve("b.txt"), "b");
      Files.createDirectories(left.resolve("folder"));

      workspace = new Workspace(newPanel(), newPanel());
      workspace.left().navigate(left);
      workspace.right().navigate(right);
      FileCommands.register(registry, workspace, host);
   }

   @AfterEach
   void tearDown() throws IOException {
      fileSystem.close();
   }

   @Test
   void f5CopiesTheCursorEntryToTheOtherPanelsFolder() {
      workspace.left().setCursor(left.resolve("a.txt"));
      host.target = Optional.of(right);

      run("F5");

      assertEquals("Copy", host.verb);
      assertEquals(right, host.suggested);
      assertEquals(new Operation.Copy(List.of(left.resolve("a.txt")), right), host.started.get(0));
   }

   @Test
   void copyActsOnTheMarkedEntriesInsteadOfTheCursor() {
      workspace.left().toggleMark(left.resolve("b.txt"));
      workspace.left().toggleMark(left.resolve("a.txt"));
      workspace.left().setCursor(left.resolve("folder"));
      host.target = Optional.of(right);

      run("F5");

      assertEquals(new Operation.Copy(List.of(left.resolve("a.txt"), left.resolve("b.txt")), right),
            host.started.get(0));
   }

   @Test
   void clipboardKeysAreAliasesOfCopyAndMove() {
      workspace.left().setCursor(left.resolve("a.txt"));
      host.target = Optional.of(right);

      run("Mod+C");
      run("Mod+V");
      run("Mod+X");

      assertEquals(
            List.of(new Operation.Copy(List.of(left.resolve("a.txt")), right),
                  new Operation.Copy(List.of(left.resolve("a.txt")), right),
                  new Operation.Move(List.of(left.resolve("a.txt")), right)),
            host.started);
   }

   @Test
   void theTargetTypedByTheUserIsUsed() {
      workspace.left().setCursor(left.resolve("a.txt"));
      Path elsewhere = fileSystem.getPath("/elsewhere");
      host.target = Optional.of(elsewhere);

      run("F6");

      assertEquals("Move", host.verb);
      assertEquals(new Operation.Move(List.of(left.resolve("a.txt")), elsewhere), host.started.get(0));
   }

   @Test
   void cancellingTheTargetDialogStartsNothing() {
      workspace.left().setCursor(left.resolve("a.txt"));
      host.target = Optional.empty();

      run("F5");

      assertTrue(host.started.isEmpty());
   }

   @Test
   void afterACopyTheMarksAreClearedAndBothPanelsReload() throws IOException {
      workspace.left().toggleMark(left.resolve("a.txt"));
      host.target = Optional.of(right);
      run("F5");

      Files.writeString(right.resolve("a.txt"), "copied");
      host.finishAll();

      assertTrue(workspace.left().marked().isEmpty());
      assertTrue(workspace.right().entries().stream().anyMatch(entry -> entry.name().equals("a.txt")));
   }

   @Test
   void copyIsDisabledWithoutTargetFolderOrItems() throws IOException {
      Path empty = Files.createDirectories(fileSystem.getPath("/empty"));
      workspace.left().navigate(empty);

      assertFalse(registry.find("file.copy").orElseThrow().isEnabled());
      assertFalse(registry.find("file.delete").orElseThrow().isEnabled());
      assertFalse(registry.find("file.rename").orElseThrow().isEnabled());
      assertTrue(registry.find("file.mkdir").orElseThrow().isEnabled());
   }

   @Test
   void renameAsksForANewNameAndPutsTheCursorOnIt() {
      workspace.left().setCursor(left.resolve("a.txt"));
      host.name = Optional.of("renamed.txt");

      run("F2");

      assertEquals("a.txt", host.initialName);
      assertEquals(new Operation.Rename(left.resolve("a.txt"), "renamed.txt"), host.started.get(0));
   }

   @Test
   void renameWithTheSameNameDoesNothing() {
      workspace.left().setCursor(left.resolve("a.txt"));
      host.name = Optional.of("a.txt");

      run("Shift+F6");

      assertTrue(host.started.isEmpty());
   }

   @Test
   void renameIgnoresMarksAndActsOnTheCursorEntry() {
      workspace.left().toggleMark(left.resolve("b.txt"));
      workspace.left().setCursor(left.resolve("a.txt"));
      host.name = Optional.of("x.txt");

      run("F2");

      assertEquals(new Operation.Rename(left.resolve("a.txt"), "x.txt"), host.started.get(0));
   }

   @Test
   void mkdirCreatesAFolderInTheActivePanel() {
      host.name = Optional.of("  new folder ");

      run("F7");

      assertEquals(new Operation.MakeDirectory(left.resolve("new folder")), host.started.get(0));
   }

   @Test
   void mkdirRejectsNamesWithSeparators() {
      host.name = Optional.of("a/b");

      run("F7");

      assertTrue(host.started.isEmpty());
   }

   @Test
   void deleteAsksForConfirmationAndStartsTheOperation() {
      workspace.left().toggleMark(left.resolve("a.txt"));
      host.confirm = true;

      run("F8");

      assertEquals(List.of(left.resolve("a.txt")), host.confirmed.stream().map(FsEntry::path).toList());
      assertEquals(new Operation.Delete(List.of(left.resolve("a.txt"))), host.started.get(0));
   }

   @Test
   void declinedDeleteStartsNothing() {
      workspace.left().setCursor(left.resolve("a.txt"));
      host.confirm = false;

      run("Shift+F8");

      assertTrue(host.started.isEmpty());
   }

   @Test
   void operationsActOnTheActivePanelAfterASwitch() throws IOException {
      Files.writeString(right.resolve("r.txt"), "r");
      workspace.right().refresh();
      workspace.switchActive();
      workspace.right().setCursor(right.resolve("r.txt"));
      host.target = Optional.of(left);

      run("F5");

      assertEquals(new Operation.Copy(List.of(right.resolve("r.txt")), left), host.started.get(0));
   }

   private PanelState newPanel() {
      return new PanelState(new DirectoryService(), Runnable::run, Runnable::run);
   }

   private void run(String binding) {
      assertTrue(registry.find(KeyBinding.parse(binding)).orElseThrow().run(), binding + " did not run");
   }

   private static final class FakeHost implements FileOperationHost {

      private final List<Operation> started = new ArrayList<>();
      private final List<Runnable> afterwards = new ArrayList<>();
      private final List<FsEntry> confirmed = new ArrayList<>();

      private Optional<Path> target = Optional.empty();
      private Optional<String> name = Optional.empty();
      private boolean confirm;
      private String verb;
      private Path suggested;
      private String initialName;

      @Override
      public Optional<Path> askTargetFolder(String verb, List<FsEntry> items, Path suggested) {
         this.verb = verb;
         this.suggested = suggested;

         return target;
      }

      @Override
      public Optional<String> askName(String title, String label, String initial) {
         this.initialName = initial;

         return name;
      }

      @Override
      public boolean confirmDelete(List<FsEntry> items) {
         confirmed.addAll(items);

         return confirm;
      }

      @Override
      public void start(Operation operation, Runnable afterwards) {
         started.add(operation);
         this.afterwards.add(afterwards);
      }

      private void finishAll() {
         afterwards.forEach(Runnable::run);
      }
   }
}
