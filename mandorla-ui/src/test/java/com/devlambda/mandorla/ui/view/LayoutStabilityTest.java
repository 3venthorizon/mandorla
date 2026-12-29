package com.devlambda.mandorla.ui.view;

import com.devlambda.mandorla.core.command.CommandRegistry;
import com.devlambda.mandorla.core.command.DefaultCommands;
import com.devlambda.mandorla.core.fs.FileEntry;
import com.devlambda.mandorla.core.fs.FileOpener;
import com.devlambda.mandorla.core.fs.FileSource;
import com.devlambda.mandorla.core.fs.NioFileSource;
import com.devlambda.mandorla.core.fs.UnixAttributes;
import com.devlambda.mandorla.core.operation.AttributeChange;
import com.devlambda.mandorla.core.operation.Conflict;
import com.devlambda.mandorla.core.operation.Decision;
import com.devlambda.mandorla.core.operation.Decision.Choice;
import com.devlambda.mandorla.core.operation.Job;
import com.devlambda.mandorla.core.palette.CommandItems;
import com.devlambda.mandorla.core.palette.FileItems;
import com.devlambda.mandorla.core.palette.Palette;
import com.devlambda.mandorla.core.panel.PanelModel;
import com.devlambda.mandorla.core.panel.Places;
import com.devlambda.mandorla.core.panel.Side;
import com.devlambda.mandorla.core.panel.Sort;
import com.devlambda.mandorla.core.panel.Workspace;
import com.devlambda.mandorla.core.preview.FilePreviewer;
import com.devlambda.mandorla.core.properties.NioPropertyReader;
import com.devlambda.mandorla.core.server.Server;
import com.devlambda.mandorla.core.server.ServerPrompts;
import com.devlambda.mandorla.core.settings.Preferences;
import com.devlambda.mandorla.core.settings.Settings;
import com.devlambda.mandorla.ui.SystemClipboard;
import com.devlambda.mandorla.ui.Theme;
import com.devlambda.mandorla.ui.View;
import com.devlambda.mandorla.ui.icon.LineIcons;
import com.google.common.jimfs.Configuration;
import com.google.common.jimfs.Jimfs;
import javafx.application.Platform;
import javafx.event.Event;
import javafx.event.EventType;
import javafx.geometry.Bounds;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.FileSystem;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/// Neither switching sides nor what a panel shows may change the layout.
class LayoutStabilityTest {

   private static final List<String> REGIONS = List.of(".panel-view", ".folder-tree", ".center-toolbar",
         ".breadcrumb", ".columns", ".file-row", ".panel-footer", ".tool-button");
   private static final List<String> OPENED = new ArrayList<>();
   private static final List<Job> JOBS = new ArrayList<>();
   private static final String DEEP = "a-rather-long-folder-name/".repeat(10) + "end";
   private static final Executor DIRECT = Runnable::run;

   @BeforeAll
   static void startToolkit() {
      Runnable nothing = () -> { };
      try {
         Platform.startup(nothing);
      } catch (IllegalStateException alreadyStarted) {
         // Started by an earlier test class.
      } catch (UnsupportedOperationException headless) {
         assumeTrue(false, "No graphics toolkit available");
      }
   }

   @Test
   void switchingSidesMovesNothing() throws Exception {
      List<Map<String, Bounds>> both = onFxThread(LayoutStabilityTest::measureSwitch);
      assertFalse(both.get(0).isEmpty());
      assertEquals(both.get(0), both.get(1));
   }

   @Test
   void aDeepPathScrollsTheTreeAndLeavesThePanelsAlone() throws Exception {
      onFxThread(LayoutStabilityTest::checkDeepPath);
   }

   @Test
   void draggingAHandleResizesOnlyWithinTheMinimums() throws Exception {
      onFxThread(LayoutStabilityTest::checkDragging);
   }

   @Test
   void panelsCanBeSetUpBeforeAFolderIsOpen() throws Exception {
      onFxThread(LayoutStabilityTest::checkSetUpBeforeOpening);
   }

   private static Boolean checkSetUpBeforeOpening() {
      NioFileSource source = new NioFileSource(Jimfs.newFileSystem(Configuration.unix()));
      Workspace workspace = new Workspace(new PanelModel(source, DIRECT, DIRECT),
            new PanelModel(source, DIRECT, DIRECT));
      show(workspace);
      workspace.panel(Side.LEFT).setSort(new Sort(Sort.Key.SIZE, false));
      workspace.panel(Side.LEFT).setShowHidden(true);
      return true;
   }

   @Test
   void promptsMoveNothingAndAllGetTheirTurn() throws Exception {
      onFxThread(LayoutStabilityTest::checkPrompts);
   }

   private static Boolean checkPrompts() {
      InlinePrompts prompts = new InlinePrompts(new LineIcons());
      Region root = show(workspace(), prompts);
      Map<String, Bounds> before = bounds(root);
      FileEntry file = new FileEntry(Path.of("x.txt"), "x.txt", false, false, 1, Instant.EPOCH, false);
      CompletableFuture<Decision> first = new CompletableFuture<>();
      CompletableFuture<Decision> second = new CompletableFuture<>();
      AtomicReference<String> name = new AtomicReference<>();
      prompts.name(Side.LEFT, "Rename", "a.txt", n -> Optional.empty(), name::set);
      Node field = root.getScene().getFocusOwner();
      prompts.conflict(Side.RIGHT, new Conflict(file, file, false), first);
      prompts.conflict(Side.RIGHT, new Conflict(file, file, true), second);
      assertEquals(before, bounds(root));
      assertEquals(field, root.getScene().getFocusOwner(), "a conflict took the keyboard from a name being typed");

      press(root, KeyCode.ENTER);
      assertEquals("a.txt", name.get());
      press(root, KeyCode.R);
      press(root, KeyCode.ENTER);
      assertFalse(first.isDone(), "answered by a key that is not an option");
      press(root, KeyCode.A);
      press(root, KeyCode.K);
      assertEquals(new Decision(Choice.KEEP_BOTH, true), first.join());
      press(root, KeyCode.R);
      assertEquals(new Decision(Choice.REPLACE, false), second.join());
      assertTrue(root.lookupAll(".prompt-card").isEmpty());
      return true;
   }

   @Test
   void serversAreChosenTypedAndForgotten() throws Exception {
      onFxThread(LayoutStabilityTest::checkServers);
   }

   private static Boolean checkServers() {
      InlinePrompts prompts = new InlinePrompts(new LineIcons());
      ServerCards cards = new ServerCards(prompts, new LineIcons(), Path.of(".ssh"));
      Region root = show(workspace(), prompts);
      Map<String, Bounds> before = bounds(root);
      List<Server> known = List.of(new Server("amy", "web01", 22), new Server("root", "nas", 2222));
      BiFunction<String, String, Optional<String>> problem =
            (t, k) -> t.isEmpty() ? Optional.of("Empty") : Optional.empty();
      List<String> typed = new ArrayList<>();
      BiConsumer<String, String> chosen = (t, k) -> typed.add(t + " " + k);
      List<Server> forgotten = new ArrayList<>();
      cards.server(Side.LEFT, known, problem, chosen, forgotten::add);
      assertEquals(before, bounds(root));
      press(root, KeyCode.ENTER);
      assertEquals("Empty", ((Label) root.lookup(".prompt-error")).getText());
      ((Button) root.lookup(".server-forget")).fire();
      assertEquals(List.of(known.getFirst()), forgotten);
      // Past the key file and its button, round to the first server.
      press(root, KeyCode.TAB);
      press(root, KeyCode.TAB);
      press(root, KeyCode.TAB);
      press(root, KeyCode.ENTER);
      cards.server(Side.LEFT, List.of(), problem, chosen, forgotten::add);
      ((TextField) root.getScene().getFocusOwner()).setText("eve@x");
      press(root, KeyCode.TAB);
      ((TextField) root.getScene().getFocusOwner()).setText("deploy");
      press(root, KeyCode.ENTER);
      assertEquals(List.of("root@nas:2222 ", "eve@x deploy"), typed);
      return true;
   }

   @Test
   void aboutOpensFromTheLogoAndMovesNothing() throws Exception {
      onFxThread(LayoutStabilityTest::checkAbout);
   }

   @Test
   void everyQuestionAboutAServerIsAnswered() throws Exception {
      onFxThread(LayoutStabilityTest::checkServerQuestions);
   }

   private static Boolean checkServerQuestions() {
      InlinePrompts prompts = new InlinePrompts(new LineIcons());
      ServerCards cards = new ServerCards(prompts, new LineIcons(), Path.of(".ssh"));
      Region root = show(workspace(), prompts);
      List<Object> answers = new ArrayList<>();
      ServerPrompts.Question question = new ServerPrompts.Question("Title", "Detail", "Yes", "No");
      Runnable hide = cards.busy(Side.LEFT, "Connecting", () -> answers.add("cancelled"));
      cards.ask(Side.LEFT, question, true, answers::add);
      cards.secret(Side.LEFT, question, "", answers::add);
      cards.secret(Side.LEFT, question, "", answers::add);
      hide.run();
      press(root, KeyCode.ENTER);
      assertEquals(List.of(), answers, "answered by a habitual Enter");
      press(root, KeyCode.T);
      ((PasswordField) root.getScene().getFocusOwner()).setText("secret");
      press(root, KeyCode.ENTER);
      press(root, KeyCode.ESCAPE);
      assertEquals(List.of(true, Optional.of("secret"), Optional.empty()), answers);
      cards.busy(Side.LEFT, "Connecting", () -> answers.add("cancelled"));
      press(root, KeyCode.ESCAPE);
      assertEquals("cancelled", answers.getLast());
      assertTrue(root.lookupAll(".prompt-card").isEmpty());
      return true;
   }

   @Test
   void unixColumnsAppearOnlyWhereTheyExistAndFit() throws Exception {
      onFxThread(LayoutStabilityTest::checkUnixColumns);
   }

   private static Boolean checkUnixColumns() {
      assertEquals(Map.of("mode", 0L, "owner", 0L), columnsAt(workspace(), 1440));
      assertEquals(Map.of("mode", 2L, "owner", 0L), columnsAt(unixWorkspace(), 1440));
      assertEquals(Map.of("mode", 2L, "owner", 2L), columnsAt(unixWorkspace(), 1920));
      Workspace workspace = unixWorkspace();
      Region root = show(workspace);
      Map<String, Bounds> before = bounds(root);
      root.lookupAll(".panel-footer .cursor-owner").forEach(
            l -> assertEquals("dewald:users", ((Label) l).getText()));
      workspace.switchActive();
      assertEquals(before, bounds(root));
      return true;
   }

   private static Map<String, Long> columnsAt(Workspace workspace, double width) {
      Region root = show(workspace);
      bounds(root);
      root.resize(width, 900);
      root.layout();
      return Map.of("mode", visible(root, ".columns .mode"), "owner", visible(root, ".columns .owner"));
   }

   private static long visible(Region root, String selector) {
      return root.lookupAll(selector).stream()
            .filter(Node::isVisible)
            .count();
   }

   @Test
   void permissionsAreChangedByButtonAndByNumber() throws Exception {
      onFxThread(LayoutStabilityTest::checkPermissions);
   }

   private static Boolean checkPermissions() {
      InlinePrompts prompts = new InlinePrompts(new LineIcons());
      Region root = show(unixWorkspace(), prompts);
      Map<String, Bounds> before = bounds(root);
      AtomicReference<AttributeChange> change = new AtomicReference<>();
      UnixAttributes script = new UnixAttributes(02750, "dewald", "www");
      UnixAttributes page = new UnixAttributes(0644, "dewald", "users");

      prompts.permissions(Side.LEFT, "One", List.of(script), change::set);
      assertEquals(before, bounds(root));
      TextField mode = (TextField) root.lookup(".permission-mode");
      assertEquals(mode, root.getScene().getFocusOwner());
      assertEquals("2750", mode.getText());
      assertEquals("rwxr-s---", ((Label) root.lookup(".permission-symbols")).getText());
      mode.setText("9");
      press(root, KeyCode.ENTER);
      assertEquals(1, root.lookupAll(".prompt-card").size(), "accepted a mode that does not exist");
      mode.setText("640");
      assertEquals("rw-r-S---", ((Label) root.lookup(".permission-symbols")).getText());
      press(root, KeyCode.ENTER);
      assertEquals(new AttributeChange(0, 0110, Optional.empty(), Optional.empty()), change.getAndSet(null));

      prompts.permissions(Side.LEFT, "Two", List.of(script, page), change::set);
      bounds(root);
      mode = (TextField) root.lookup(".permission-mode");
      assertEquals("", mode.getText());
      // Whether the owner and group may run it, and others read it.
      assertEquals(3, root.lookupAll(".permission:mixed").size());
      List<TextField> names = root.lookupAll(".permission-name").stream()
            .map(TextField.class::cast)
            .toList();
      assertEquals(List.of("dewald", ""),
            names.stream()
                  .map(TextField::getText)
                  .toList());
      names.getFirst().requestFocus();
      click(names.getFirst(), MouseButton.PRIMARY);
      assertEquals(names.getFirst(), root.getScene().getFocusOwner(), "the card took the keyboard from a field");
      names.getLast().setText("www");
      ((ToggleButton) root.lookup(".permission:mixed")).fire();
      press(root, KeyCode.ENTER);
      assertEquals(Optional.of("www"), change.get().group());
      assertEquals(Optional.empty(), change.get().owner());
      assertEquals(1, Integer.bitCount(change.get().set()));
      assertEquals(0, change.getAndSet(null).clear());

      prompts.permissions(Side.LEFT, "Nothing", List.of(page), change::set);
      press(root, KeyCode.ENTER);
      assertEquals(null, change.get());
      assertTrue(root.lookupAll(".prompt-card").isEmpty());
      return true;
   }

   /// Every file belongs to `dewald` and `users`.
   private static Workspace unixWorkspace() {
      FileSystem fs = Jimfs.newFileSystem(Configuration.unix());
      UnixAttributes attributes = new UnixAttributes(0644, "dewald", "users");
      FileSource source = new FileSource() {

         @Override
         public List<FileEntry> list(Path folder) {
            return List.of(new FileEntry(folder.resolve("x.txt"), "x.txt", false, false, 1, Instant.EPOCH, false,
                  Optional.of(attributes)));
         }

         @Override
         public List<Path> roots() {
            return List.of(fs.getPath("/"));
         }

         @Override
         public Optional<Space> space(Path path) {
            return Optional.empty();
         }
      };
      Workspace workspace = new Workspace(new PanelModel(source, DIRECT, DIRECT),
            new PanelModel(source, DIRECT, DIRECT));
      workspace.panel(Side.LEFT).navigate(fs.getPath("/a"));
      workspace.panel(Side.RIGHT).navigate(fs.getPath("/b"));
      return workspace;
   }

   @Test
   void thePaletteMovesNothingAndGivesTheKeyboardBack() throws Exception {
      onFxThread(LayoutStabilityTest::checkPalette);
   }

   private static Boolean checkPalette() {
      InlinePrompts prompts = new InlinePrompts(new LineIcons());
      Workspace workspace = workspace();
      Region root = show(workspace, prompts);
      Scene scene = root.getScene();
      Node files = root.lookup(".file-list");
      files.requestFocus();
      Map<String, Bounds> before = bounds(root);
      openPalette(root);
      assertEquals(before, bounds(root));
      TextField field = (TextField) scene.getFocusOwner();
      ListView<?> results = (ListView<?>) root.lookup(".palette-results");
      Node box = root.lookup(".palette");
      Bounds above = box.localToScene(box.getLayoutBounds());
      Bounds list = results.localToScene(results.getLayoutBounds());
      assertEquals(above.getMinX(), list.getMinX(), 1);
      assertEquals(above.getWidth(), list.getWidth(), 1);
      assertTrue(list.getMinY() >= above.getMaxY() && list.getHeight() > 300, "misplaced: " + list);

      press(root, KeyCode.UP);
      assertEquals(results.getItems().size() - 1, results.getSelectionModel().getSelectedIndex());
      press(root, KeyCode.TAB);
      assertEquals(Side.LEFT, workspace.activeSide(), "a key meant for the palette ran a command");

      FileEntry file = new FileEntry(Path.of("x.txt"), "x.txt", false, false, 1, Instant.EPOCH, false);
      CompletableFuture<Decision> answer = new CompletableFuture<>();
      prompts.conflict(Side.RIGHT, new Conflict(file, file, true), answer);
      assertEquals(field, scene.getFocusOwner(), "a conflict took the keyboard from the palette");
      answer.complete(Decision.CANCEL);
      assertEquals(field, scene.getFocusOwner(), "closing a card took the keyboard from the palette");

      field.setText("file.t");
      press(root, KeyCode.ENTER);
      assertEquals("file.txt", workspace.active().cursorEntry().orElseThrow().name());
      assertEquals(files, scene.getFocusOwner());
      assertFalse(results.getParent().isVisible());

      openPalette(root);
      assertEquals("", field.getText());
      field.setText("switch");
      press(root, KeyCode.ENTER);
      assertEquals(Side.RIGHT, workspace.activeSide());
      Node other = scene.getFocusOwner();
      assertTrue(other != files && other.getStyleClass().contains("file-list"), "focus is on " + other);

      openPalette(root);
      press(root, KeyCode.ESCAPE);
      assertFalse(results.getParent().isVisible());
      assertEquals(other, scene.getFocusOwner());
      openPalette(root);
      root.lookup(".top-bar .logo").fireEvent(mouse(MouseEvent.MOUSE_PRESSED, 0));
      assertFalse(results.getParent().isVisible(), "a click elsewhere left the palette open");

      field.fireEvent(mouse(MouseEvent.MOUSE_PRESSED, 0));
      assertEquals(field, scene.getFocusOwner());
      field.setText("switch");
      bounds(root);
      Node row = root.lookup(".palette-results .list-cell .label");
      row.fireEvent(mouse(MouseEvent.MOUSE_PRESSED, 0));
      assertTrue(results.getParent().isVisible(), "closed before the click arrived");
      row.fireEvent(mouse(MouseEvent.MOUSE_CLICKED, 0));
      assertFalse(results.getParent().isVisible());
      assertEquals(Side.LEFT, workspace.activeSide());
      return true;
   }

   @Test
   void theStarFollowsItsFolder() throws Exception {
      onFxThread(LayoutStabilityTest::checkStar);
   }

   private static Boolean checkStar() {
      Workspace workspace = workspace();
      Region root = show(workspace);
      Map<String, Bounds> before = bounds(root);
      ((Button) root.lookup(".favourite-star")).fire();
      assertEquals(1, root.lookupAll(".favourite-star:favourite").size());
      assertEquals(before, bounds(root));
      workspace.mirror();
      assertEquals(2, root.lookupAll(".favourite-star:favourite").size());
      workspace.active().up();
      assertEquals(1, root.lookupAll(".favourite-star:favourite").size());
      return true;
   }

   @Test
   void thePreviewFollowsTheCursorAndMovesNothing() throws Exception {
      onFxThread(LayoutStabilityTest::checkPreview);
   }

   private static Boolean checkPreview() {
      Workspace workspace = workspace();
      Region root = show(workspace);
      PanelModel left = workspace.panel(Side.LEFT);
      left.setCursor(left.entries().size() - 1);
      root.lookup(".file-list").requestFocus();
      Map<String, Bounds> before = bounds(root);
      assertEquals(0, root.lookupAll(".tool-button:selected").size());
      press(root, KeyCode.F3);
      assertEquals(before, bounds(root));
      assertEquals(1, root.lookupAll(".tool-button:selected").size());
      Button view = (Button) root.lookup(".tool-button:selected");
      assertEquals("file.txt", ((Label) root.lookup(".preview-name")).getText());
      Bounds preview = boundsOf(root.lookup(".preview"));
      assertTrue(before.get(".panel-view#1").contains(preview), "not in the other panel: " + preview);

      left.setCursor(0);
      assertEquals(left.entries().getFirst().name(), ((Label) root.lookup(".preview-name")).getText());
      press(root, KeyCode.TAB);
      bounds(root);
      assertEquals("other", ((Label) root.lookup(".preview-name")).getText());
      assertTrue(before.get(".panel-view#0").contains(boundsOf(root.lookup(".preview"))));
      ((Button) root.lookup(".preview-close")).fire();
      assertTrue(root.lookupAll(".preview").isEmpty());
      assertEquals(0, root.lookupAll(".tool-button:selected").size(), "closed, but its button looks selected");
      view.fire();
      assertEquals(1, root.lookupAll(".preview").size());
      assertEquals(view, root.lookup(".tool-button:selected"));
      view.fire();
      assertTrue(root.lookupAll(".preview").isEmpty());
      assertEquals(0, root.lookupAll(".tool-button:selected").size());
      return true;
   }

   @Test
   void thePropertiesTakeThePlaceOfThePreviewAndMoveNothing() throws Exception {
      onFxThread(LayoutStabilityTest::checkProperties);
   }

   private static Boolean checkProperties() {
      Workspace workspace = workspace();
      InlinePrompts prompts = new InlinePrompts(new LineIcons());
      Region root = show(workspace, prompts);
      PanelModel left = workspace.panel(Side.LEFT);
      left.setCursor(left.entries().size() - 1);
      root.lookup(".file-list").requestFocus();
      Map<String, Bounds> before = bounds(root);
      press(root, KeyCode.F9);
      assertEquals(before, bounds(root));
      assertEquals("file.txt", ((Label) root.lookup(".properties-name")).getText());
      assertTrue(before.get(".panel-view#1").contains(boundsOf(root.lookup(".properties"))));
      assertTrue(values(root).contains("10 bytes"), values(root).toString());
      assertEquals(1, root.lookupAll(".tool-button:selected").size());

      press(root, KeyCode.F3);
      assertTrue(root.lookupAll(".properties").isEmpty());
      assertEquals(1, root.lookupAll(".preview").size());
      assertEquals(1, root.lookupAll(".tool-button:selected").size());
      press(root, KeyCode.F9);
      assertTrue(root.lookupAll(".preview").isEmpty());

      left.setCursor(0);
      assertEquals(left.entries().getFirst().name(), ((Label) root.lookup(".properties-name")).getText());
      left.markAll();
      bounds(root);
      assertEquals(left.entries().size() + " items", ((Label) root.lookup(".properties-name")).getText());

      // The modified time is asked for in a card, and changed by a job.
      int jobs = JOBS.size();
      root.lookupAll(".property-button").stream()
            .map(Button.class::cast)
            .filter(b -> b.getText().contains(","))
            .findFirst()
            .orElseThrow()
            .fire();
      TextField field = (TextField) root.lookup(".prompt-slot .text-field");
      field.setText("not a time");
      press(root, KeyCode.ENTER);
      assertEquals(jobs, JOBS.size());
      field.setText("2026-12-12 14:37");
      press(root, KeyCode.ENTER);
      assertEquals(jobs + 1, JOBS.size());
      assertEquals(left.entries().size(), JOBS.getLast().sources().size());

      press(root, KeyCode.TAB);
      assertTrue(before.get(".panel-view#0").contains(boundsOf(root.lookup(".properties"))));
      press(root, KeyCode.F9);
      assertTrue(root.lookupAll(".properties").isEmpty());
      assertEquals(0, root.lookupAll(".tool-button:selected").size());
      return true;
   }

   @Test
   void statisticsFilterThePanelAndMoveNothing() throws Exception {
      onFxThread(LayoutStabilityTest::checkStatistics);
   }

   private static Boolean checkStatistics() {
      Workspace workspace = workspace();
      Region root = show(workspace);
      PanelModel left = workspace.panel(Side.LEFT);
      root.lookup(".file-list").requestFocus();
      Map<String, Bounds> before = bounds(root);
      press(root, KeyCode.F12);
      assertEquals(before, bounds(root));
      assertTrue(before.get(".panel-view#1").contains(boundsOf(root.lookup(".statistics"))));
      assertEquals(1, root.lookupAll(".tool-button:selected").size());
      TextField name = (TextField) root.getScene().getFocusOwner();
      assertEquals(5, root.lookupAll(".stat-chart").size(), "all but depth");

      name.setText("FILE");
      assertEquals(List.of("file.txt"),
            left.entries().stream()
                  .map(e -> e.name())
                  .toList());
      assertTrue(root.lookup(".filter-bar").isVisible());
      assertEquals("1 of 3", ((Label) root.lookup(".filter-count")).getText());
      press(root, KeyCode.ESCAPE);
      assertEquals("", name.getText());
      assertTrue(left.filter().isEmpty());
      assertFalse(root.lookup(".filter-bar").isVisible());

      // Size comes first, then Type, whose first column holds the folders.
      bounds(root);
      Node type = List.copyOf(root.lookupAll(".stat-plot")).get(1);
      clickAt(type, 3, 10);
      assertEquals(2, left.entries().size());
      assertTrue(
            left.entries().stream()
                  .allMatch(e -> e.directory()));
      assertEquals(1, root.lookupAll(".stat-brush").size(), "the picked type is framed");
      assertEquals(2, root.lookupAll(".stat-handle").size(), "with a handle at each end");
      ((Button) root.lookup(".filter-clear")).fire();
      assertEquals(3, left.entries().size());

      ((ToggleButton) root.lookup(".stat-switch")).fire();
      Map<String, Bounds> deep = bounds(root);
      assertEquals(before.get(".panel-view#0"), deep.get(".panel-view#0"));
      assertEquals(before.get(".panel-view#1"), deep.get(".panel-view#1"));
      assertTrue(root.lookup(".icicle").isVisible());
      assertEquals(212, boundsOf(root.lookup(".icicle")).getWidth(), 1);
      assertEquals(6, root.lookupAll(".stat-chart").size(), "with depth");
      assertTrue(left.entries().size() > 3);
      assertTrue(((Label) root.lookup(".filter-text")).getText().contains("with subfolders"));

      name.requestFocus();
      press(root, KeyCode.F12);
      assertTrue(root.lookupAll(".statistics").isEmpty());
      assertFalse(root.lookup(".icicle").isVisible());
      assertTrue(left.filter().isPresent(), "the filter stays when the charts close");
      return true;
   }

   private static void clickAt(Node node, double x, double y) {
      Point2D at = node.localToScene(x, y);
      for (EventType<MouseEvent> type : List.of(MouseEvent.MOUSE_PRESSED, MouseEvent.MOUSE_RELEASED)) {
         node.fireEvent(new MouseEvent(type, at.getX(), at.getY(), at.getX(), at.getY(), MouseButton.PRIMARY, 1,
               false, false, false, false, true, false, false, false, false, true, null));
      }
   }

   private static List<String> values(Region root) {
      return root.lookupAll(".property-value").stream()
            .map(n -> ((Label) n).getText())
            .toList();
   }

   @Test
   void settingsTakeEffectAtOnceAndMoveNothing() throws Exception {
      onFxThread(LayoutStabilityTest::checkSettings);
   }

   private static Boolean checkSettings() {
      Workspace workspace = workspace();
      Preferences preferences = new Preferences();
      InlinePrompts prompts = new InlinePrompts(new LineIcons());
      Region root = show(workspace, prompts, preferences);
      Scene scene = root.getScene();
      Node files = root.lookup(".file-list");
      files.requestFocus();
      Map<String, Bounds> before = bounds(root);
      Button opener = (Button) root.lookup(".settings-button");
      opener.fire();
      assertEquals(before, bounds(root));
      Node card = root.lookup(".settings-card");
      assertEquals(1428, boundsOf(card).getMaxX(), 1);
      assertTrue(boundsOf(card).getMinY() >= boundsOf(opener).getMaxY(), "over its button");
      assertEquals("Found", ((Label) root.lookup(".settings-editor-name")).getText());

      List<ToggleButton> themes = root.lookupAll(".settings-choices .settings-choice").stream()
            .map(ToggleButton.class::cast)
            .toList();
      for (int i : new int[]{2, 2, 1}) {
         themes.get(i).fire();
         assertEquals(Settings.Theme.values()[i == 2 ? 2 : 1], preferences.theme());
         assertTrue(themes.get(i).isSelected());
         assertEquals(1,
               themes.stream()
                     .filter(ToggleButton::isSelected)
                     .count());
         assertTrue(scene.getStylesheets().getLast().endsWith(i == 2 ? "dark.css" : "light.css"));
      }

      Button reset = (Button) root.lookupAll(".settings-choice.small").stream()
            .filter(Node::isDisabled)
            .findFirst()
            .orElseThrow();
      preferences.setEditor(Optional.of(Path.of("tools", "My.Editor.exe")));
      assertEquals("My.Editor", ((Label) root.lookup(".settings-editor-name")).getText());
      reset.requestFocus();
      press(root, KeyCode.ENTER);
      assertEquals(Optional.empty(), preferences.editor());
      assertTrue(card.getParent().isVisible(), "closed because its button was disabled");

      ((ToggleButton) root.lookup(".settings-switch")).fire();
      assertTrue(workspace.active().showHidden() && workspace.inactive().showHidden());
      press(root, KeyCode.TAB);
      assertEquals(Side.LEFT, workspace.activeSide(), "a key meant for the card ran a command");
      press(root, KeyCode.ESCAPE);
      assertFalse(card.getParent().isVisible());
      assertEquals(files, scene.getFocusOwner());

      press(root, KeyCode.COMMA, true);
      assertTrue(card.getParent().isVisible());
      opener.fireEvent(mouse(MouseEvent.MOUSE_PRESSED, 0));
      opener.fire();
      assertFalse(card.getParent().isVisible(), "its button does not close it");
      opener.fire();
      root.lookup(".top-bar .logo").fireEvent(mouse(MouseEvent.MOUSE_PRESSED, 0));
      assertFalse(card.getParent().isVisible(), "a click elsewhere left it open");
      return true;
   }

   @Test
   void theSideButtonsOfTheMouseGoBackAndForward() throws Exception {
      onFxThread(LayoutStabilityTest::checkSideButtons);
   }

   private static Boolean checkAbout() {
      Region root = show(workspace());
      root.lookup(".file-list").requestFocus();
      Map<String, Bounds> before = bounds(root);
      Button logo = (Button) root.lookup(".logo-button");
      logo.fire();
      assertEquals(before, bounds(root));
      Node card = root.lookup(".about-card");
      assertEquals(12, boundsOf(card).getMinX(), 1);
      assertTrue(boundsOf(card).getMaxY() < 600, "cut off in a small window");
      ((Button) root.lookup(".about-site")).fire();
      assertEquals("https://devlambda.co.za", OPENED.removeLast());
      ((Button) root.lookup(".about-link")).fire();
      assertEquals(List.of("https://github.com/3venthorizon/mandorla"), OPENED);
      ((Button) root.lookup(".settings-button")).fire();
      assertFalse(card.getParent().isVisible(), "open together with the settings");
      logo.fire();
      assertFalse(root.lookup(".settings-card").getParent().isVisible());
      press(root, KeyCode.ESCAPE);
      assertFalse(card.getParent().isVisible());
      return true;
   }

   private static Boolean checkSideButtons() {
      Workspace workspace = workspace();
      Region root = show(workspace);
      bounds(root);
      PanelModel left = workspace.panel(Side.LEFT);
      PanelModel right = workspace.panel(Side.RIGHT);
      Path a = left.location();
      Path b = right.location();
      left.navigate(a.resolve("folder"));
      right.navigate(b.resolve("other"));
      List<Node> headers = List.copyOf(root.lookupAll(".column.name"));
      Sort sort = right.sort();

      click(headers.get(1), MouseButton.BACK);
      assertEquals(b, right.location());
      assertEquals(a.resolve("folder"), left.location(), "went back in the panel away from the pointer");
      assertEquals(Side.RIGHT, workspace.activeSide());
      assertEquals(sort, right.sort(), "taken for an ordinary click");
      click(headers.get(1), MouseButton.FORWARD);
      assertEquals(b.resolve("other"), right.location());

      click(root.lookup(".folder-tree"), MouseButton.BACK);
      assertEquals(a, left.location());
      assertEquals(Side.LEFT, workspace.activeSide());
      click(root.lookup(".center-toolbar"), MouseButton.FORWARD);
      assertEquals(a.resolve("folder"), left.location());

      ((Button) root.lookup(".settings-button")).fire();
      click(root.lookup(".settings-title"), MouseButton.BACK);
      assertEquals(a.resolve("folder"), left.location(), "went back behind the settings");
      return true;
   }

   private static void click(Node target, MouseButton button) {
      for (EventType<MouseEvent> type : List.of(MouseEvent.MOUSE_PRESSED, MouseEvent.MOUSE_RELEASED,
            MouseEvent.MOUSE_CLICKED)) {
         target.fireEvent(new MouseEvent(type, 0, 0, 0, 0, button, 1, false, false, false, false, false, false,
               false, false, false, true, null));
      }
   }

   private static Bounds boundsOf(Node node) {
      return node.localToScene(node.getLayoutBounds());
   }

   private static void openPalette(Region root) {
      Event.fireEvent(root.getScene().getFocusOwner(),
            new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.P, true, true, false, false));
      assertTrue(root.getScene().getFocusOwner() instanceof TextField);
   }

   private static void press(Region root, KeyCode code) {
      press(root, code, false);
   }

   private static void press(Region root, KeyCode code, boolean control) {
      Event.fireEvent(root.getScene().getFocusOwner(),
            new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, control, false, false));
   }

   private static Boolean checkDragging() {
      Region root = show(workspace());
      bounds(root);
      Node handle = root.lookup(".resize-handle");
      drag(handle, 100);
      Map<String, Bounds> wider = bounds(root);
      assertEquals(312, wider.get(".folder-tree#0").getWidth(), 1);
      assertEquals(212, wider.get(".folder-tree#1").getWidth(), 1);
      assertEquals(wider.get(".panel-view#0").getWidth(), wider.get(".panel-view#1").getWidth(), 1);
      drag(handle, 5000);
      Map<String, Bounds> widest = bounds(root);
      assertEquals(280, widest.get(".panel-view#0").getWidth(), 1);
      assertEquals(1432, widest.get(".folder-tree#1").getMaxX(), 1);
      drag(handle, -5000);
      assertEquals(120, bounds(root).get(".folder-tree#0").getWidth(), 1);
      return true;
   }

   private static void drag(Node handle, double distance) {
      handle.fireEvent(mouse(MouseEvent.MOUSE_PRESSED, 0));
      handle.fireEvent(mouse(MouseEvent.MOUSE_DRAGGED, distance));
   }

   private static MouseEvent mouse(EventType<MouseEvent> type, double x) {
      return new MouseEvent(type, x, 0, x, 0, MouseButton.PRIMARY, 1, false, false, false, false, true, false, false,
            false, false, true, null);
   }

   private static <T> T onFxThread(Supplier<T> work) throws Exception {
      return CompletableFuture.supplyAsync(work, Platform::runLater).get(30, TimeUnit.SECONDS);
   }

   private static List<Map<String, Bounds>> measureSwitch() {
      Workspace workspace = workspace();
      Region root = show(workspace);
      Map<String, Bounds> leftActive = bounds(root);
      workspace.switchActive();
      return List.of(leftActive, bounds(root));
   }

   private static Boolean checkDeepPath() {
      Workspace workspace = workspace();
      Region root = show(workspace);
      Map<String, Bounds> before = bounds(root);
      assertEquals(before.get(".panel-view#0").getWidth(), before.get(".panel-view#1").getWidth(), 1);
      assertEquals(212, before.get(".folder-tree#0").getWidth(), 1);
      PanelModel left = workspace.panel(Side.LEFT);
      left.navigate(left.location().resolve(DEEP));
      Map<String, Bounds> after = bounds(root);
      for (String region : List.of(".panel-view#0", ".panel-view#1", ".folder-tree#0", ".center-toolbar#0")) {
         assertEquals(before.get(region), after.get(region), region);
      }
      assertTrue(
            root.lookupAll(".folder-tree .scroll-bar:horizontal").stream()
                  .anyMatch(Node::isVisible));

      Region current = (Region) root.lookup(".crumb.current");
      double crumbEnd = current.localToScene(current.getLayoutBounds()).getMaxX();
      assertTrue(crumbEnd <= after.get(".panel-view#0").getMaxX(), "path bar overflows: " + crumbEnd);
      assertTrue(current.getWidth() >= current.prefWidth(-1) - 1, "current folder is cut off");

      Node selected = root.lookup(".folder-tree .tree-cell:selected .tree-row .label");
      Bounds label = selected.localToScene(selected.getLayoutBounds());
      assertTrue(label.getMinX() >= 8 && label.getMaxX() <= 220, "selected folder is out of view: " + label);
      return true;
   }

   private static Workspace workspace() {
      FileSystem fs = Jimfs.newFileSystem(Configuration.unix());
      try {
         Files.createDirectories(fs.getPath("/a/folder"));
         Files.createDirectories(fs.getPath("/a").resolve(DEEP));
         Files.write(fs.getPath("/a/file.txt"), new byte[10]);
         Files.createDirectories(fs.getPath("/b/other"));
      } catch (IOException e) {
         throw new IllegalStateException(e);
      }
      NioFileSource source = new NioFileSource(fs);
      Workspace workspace = new Workspace(new PanelModel(source, DIRECT, DIRECT),
            new PanelModel(source, DIRECT, DIRECT));
      workspace.panel(Side.LEFT).navigate(fs.getPath("/a"));
      workspace.panel(Side.RIGHT).navigate(fs.getPath("/b"));
      return workspace;
   }

   private static Region show(Workspace workspace) {
      return show(workspace, new InlinePrompts(new LineIcons()));
   }

   private static Region show(Workspace workspace, InlinePrompts prompts) {
      return show(workspace, prompts, new Preferences());
   }

   private static Region show(Workspace workspace, InlinePrompts prompts, Preferences preferences) {
      FileOpener ignore = f -> { };
      View noOperations = Region::new;
      CommandRegistry registry = DefaultCommands.create(ignore);
      Palette palette = new Palette(List.of(new CommandItems(registry, workspace), new FileItems(workspace)));
      SettingsView settings = new SettingsView(registry, workspace, preferences, () -> "Found", List.of(),
            new LineIcons(), DIRECT, DIRECT);
      MainView view = new MainView(workspace, registry, new LineIcons(), palette, new Places(workspace),
            new FilePreviewer(workspace.active().source()), new NioPropertyReader(), JOBS::add, prompts,
            noOperations, settings,
            new AboutView(registry, "Version 1", OPENED::add, Optional.empty(), new LineIcons()),
            new SystemClipboard(), preferences, Clock.systemDefaultZone(), DIRECT, DIRECT);
      Region root = (Region) view.node();
      Scene scene = new Scene(root, 1440, 900);
      Theme.follow(preferences, scene);
      view.install(scene);
      workspace.panel(Side.LEFT).refresh();
      workspace.panel(Side.RIGHT).refresh();
      return root;
   }

   private static Map<String, Bounds> bounds(Region root) {
      root.resize(1440, 900);
      root.applyCss();
      root.layout();
      Map<String, Bounds> bounds = new LinkedHashMap<>();
      for (String selector : REGIONS) {
         int i = 0;
         for (Node node : root.lookupAll(selector)) {
            if (node.isVisible()) bounds.put(selector + "#" + i++, node.localToScene(node.getLayoutBounds()));
         }
      }
      return bounds;
   }
}
