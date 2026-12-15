package com.devlambda.mandorla.ui.view;

import com.devlambda.mandorla.core.command.Command;
import com.devlambda.mandorla.core.command.CommandRegistry;
import com.devlambda.mandorla.core.command.DefaultCommands;
import com.devlambda.mandorla.core.command.KeyChord;
import com.devlambda.mandorla.core.panel.Workspace;
import com.devlambda.mandorla.core.settings.Preferences;
import com.devlambda.mandorla.core.settings.Settings;
import com.devlambda.mandorla.ui.View;
import com.devlambda.mandorla.ui.icon.IconSet;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.Label;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Circle;
import javafx.stage.FileChooser;

import java.io.File;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Executor;
import java.util.function.Supplier;

/// The settings button, and the card that opens below it. The card is in a layer of its own, to be put over the
/// whole window, so that opening it moves nothing. Every choice takes effect at once.
public final class SettingsView implements View {

   private static final double MARGIN = 12;
   private static final double GAP = 2;

   private final Workspace workspace;
   private final Preferences preferences;
   private final Supplier<String> automaticEditor;
   private final IconSet icons;
   private final Executor io;
   private final Executor ui;
   private final KeyChord shortcut;
   private final Command toggleHidden;
   private final Button opener;
   private final VBox card = new VBox();
   private final Layer layer = new Layer();
   private final Map<Settings.Theme, ToggleButton> themes = new EnumMap<>(Settings.Theme.class);
   private final Label editorName = new Label();
   private final Label automatic = new Label("automatic");
   private final Button reset;
   private final ToggleButton hidden = new ToggleButton();
   private Runnable returnFocus = () -> { };

   /// `automaticEditor` names the editor used when none is chosen. It is asked on `io`.
   public SettingsView(CommandRegistry registry, Workspace workspace, Preferences preferences,
         Supplier<String> automaticEditor, IconSet icons, Executor io, Executor ui) {
      this.workspace = workspace;
      this.preferences = preferences;
      this.automaticEditor = automaticEditor;
      this.icons = icons;
      this.io = io;
      this.ui = ui;
      Command command = registry.find(DefaultCommands.SETTINGS).orElseThrow();
      registry.register(command.implemented(w -> true, w -> toggle()));
      shortcut = command.keys().getFirst();
      toggleHidden = registry.find(DefaultCommands.TOGGLE_HIDDEN).orElseThrow();

      opener = button("sliders", 18, command.tooltip(), this::toggle);
      opener.getStyleClass().setAll("settings-button");
      // Not reachable with Tab, which switches panels.
      opener.setFocusTraversable(false);
      reset = button("undo", 16, "Choose automatically", () -> chooseEditor(Optional.empty()));

      card.getStyleClass().add("settings-card");
      card.setFocusTraversable(true);
      card.getChildren().addAll(header(), themeRow(), editorRows(), hiddenRow());
      KeyRouter.keepKeys(card);
      card.addEventFilter(KeyEvent.KEY_PRESSED, this::pressed);
      layer.setVisible(false);
      layer.sceneProperty().addListener((o, was, now) -> watchFocus(now));
      preferences.onChanged(this::update);
   }

   @Override
   public Node node() {
      return opener;
   }

   Node layer() {
      return layer;
   }

   void setReturnFocus(Runnable returnFocus) {
      this.returnFocus = returnFocus;
   }

   /// To be told of every press in the window: one outside the card closes it, and still does what it does.
   void pressedAnywhere(MouseEvent event) {
      if (layer.isVisible() && !within(event.getTarget(), card) && !within(event.getTarget(), opener)) {
         close();
      }
   }

   private Node header() {
      Label title = new Label("Settings");
      title.getStyleClass().add("settings-title");
      Button close = button("close", 14, "Close", this::close);
      close.getStyleClass().setAll("settings-close");
      HBox header = new HBox(icons.icon("sliders", 18), title, space(), close);
      header.getStyleClass().add("settings-header");
      return header;
   }

   private Node themeRow() {
      HBox choices = new HBox(theme(Settings.Theme.SYSTEM, "screen", "Same as the system"),
            theme(Settings.Theme.LIGHT, "sun", "Light"), theme(Settings.Theme.DARK, "moon", "Dark"));
      choices.getStyleClass().add("settings-choices");
      return row(new Label("Theme"), space(), choices);
   }

   private ToggleButton theme(Settings.Theme theme, String icon, String tooltip) {
      ToggleButton choice = new ToggleButton(null, icons.icon(icon, 18));
      choice.getStyleClass().setAll("settings-choice");
      choice.setTooltip(new Tooltip(tooltip));
      choice.setOnAction(e -> chooseTheme(theme));
      themes.put(theme, choice);
      return choice;
   }

   private Node editorRows() {
      editorName.getStyleClass().add("settings-editor-name");
      automatic.getStyleClass().add("settings-hint");
      automatic.setMinWidth(Region.USE_PREF_SIZE);
      HBox name = new HBox(editorName, space(), automatic);
      name.getStyleClass().add("settings-editor");
      HBox.setHgrow(name, Priority.ALWAYS);
      VBox rows = new VBox(new Label("Editor"),
            row(name, button("folder", 16, "Choose a program", this::browse), reset));
      rows.getStyleClass().add("settings-group");
      return rows;
   }

   private Node hiddenRow() {
      Label keys = new Label(toggleHidden.keys().getFirst().display());
      keys.getStyleClass().add("settings-hint");
      hidden.getStyleClass().setAll("settings-switch");
      hidden.setGraphic(new Circle(8));
      hidden.setOnAction(e -> switchHidden());
      return row(new Label("Hidden files"), space(), keys, hidden);
   }

   private Button button(String icon, double size, String tooltip, Runnable action) {
      Button button = new Button(null, icons.icon(icon, size));
      button.getStyleClass().setAll("settings-choice", "small");
      button.setTooltip(new Tooltip(tooltip));
      button.setOnAction(e -> action.run());
      return button;
   }

   private static HBox row(Node... nodes) {
      HBox row = new HBox(nodes);
      row.getStyleClass().add("settings-row");
      row.setAlignment(Pos.CENTER_LEFT);
      return row;
   }

   private static Region space() {
      Region space = new Region();
      HBox.setHgrow(space, Priority.ALWAYS);
      return space;
   }

   private void toggle() {
      if (layer.isVisible()) {
         close();
      } else {
         layer.setVisible(true);
         update();
         card.requestFocus();
      }
   }

   private void close() {
      layer.setVisible(false);
      returnFocus.run();
   }

   private void chooseTheme(Settings.Theme theme) {
      preferences.setTheme(theme);
      // Also when nothing changed, as a click on the chosen one has switched it off.
      update();
   }

   private void chooseEditor(Optional<Path> editor) {
      // The button pressed may get disabled, and the keyboard would then go somewhere else.
      card.requestFocus();
      preferences.setEditor(editor);
   }

   private void browse() {
      FileChooser chooser = new FileChooser();
      chooser.setTitle("Choose an editor");
      if (File.separatorChar == '\\') {
         chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Programs", "*.exe"));
      }
      preferences.editor().map(e -> e.toFile().getParentFile())
            .or(() -> Optional.ofNullable(System.getenv("ProgramFiles")).map(File::new))
            .filter(File::isDirectory).ifPresent(chooser::setInitialDirectory);
      File chosen = chooser.showOpenDialog(card.getScene().getWindow());
      if (chosen != null) {
         chooseEditor(Optional.of(chosen.toPath()));
      }
   }

   private void switchHidden() {
      toggleHidden.run(workspace);
      update();
   }

   private void update() {
      if (!layer.isVisible()) {
         return;
      }
      themes.forEach((theme, choice) -> choice.setSelected(theme == preferences.theme()));
      hidden.setSelected(workspace.active().showHidden());
      Optional<Path> editor = preferences.editor();
      automatic.setVisible(editor.isEmpty());
      automatic.setManaged(editor.isEmpty());
      reset.setDisable(editor.isEmpty());
      editorName.setTooltip(editor.map(e -> new Tooltip(e.toString())).orElse(null));
      if (editor.isPresent()) {
         editorName.setText(nameOf(editor.get()));
      } else {
         io.execute(this::findAutomaticEditor);
      }
   }

   private void findAutomaticEditor() {
      String name = automaticEditor.get();
      ui.execute(() -> showAutomaticEditor(name));
   }

   private void showAutomaticEditor(String name) {
      if (preferences.editor().isEmpty()) {
         editorName.setText(name);
      }
   }

   private static String nameOf(Path program) {
      String name = String.valueOf(program.getFileName());
      return name.toLowerCase().endsWith(".exe") ? name.substring(0, name.length() - 4) : name;
   }

   private void pressed(KeyEvent event) {
      KeyChord chord = KeyRouter.chord(event);
      if (event.getCode() == KeyCode.ESCAPE || chord.equals(shortcut)) {
         close();
      } else if (toggleHidden.keys().contains(chord)) {
         switchHidden();
      } else if (event.getCode() == KeyCode.ENTER && event.getTarget() instanceof ButtonBase button) {
         button.fire();
      } else {
         return;
      }
      event.consume();
   }

   private void watchFocus(Scene scene) {
      if (scene != null) {
         scene.focusOwnerProperty().addListener((o, was, now) -> focusMoved(now));
      }
   }

   /// Focus that moved elsewhere in the window, to a question for instance, closes the card.
   private void focusMoved(Node owner) {
      if (owner != null && layer.isVisible() && !within(owner, card)) {
         layer.setVisible(false);
      }
   }

   private static boolean within(Object target, Node parent) {
      for (Node n = target instanceof Node node ? node : null; n != null; n = n.getParent()) {
         if (n == parent) {
            return true;
         }
      }
      return false;
   }

   private final class Layer extends Pane {

      Layer() {
         setPickOnBounds(false);
         setMinSize(0, 0);
         getChildren().add(card);
      }

      @Override
      protected void layoutChildren() {
         double width = card.prefWidth(-1);
         card.resizeRelocate(getWidth() - width - MARGIN, TopBar.HEIGHT + GAP, width, card.prefHeight(width));
      }
   }
}
