package com.devlambda.mandorla.ui.view;

import com.devlambda.mandorla.core.command.Command;
import com.devlambda.mandorla.core.command.CommandRegistry;
import com.devlambda.mandorla.core.command.DefaultCommands;
import com.devlambda.mandorla.core.command.KeyChord;
import com.devlambda.mandorla.core.palette.Palette;
import com.devlambda.mandorla.core.palette.PaletteItem;
import com.devlambda.mandorla.ui.View;
import com.devlambda.mandorla.ui.icon.IconSet;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.OverrunStyle;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;

/// The search box, and the results that drop down from it. The results are a layer of their own, to be put over the
/// whole window, so that opening them moves nothing.
public final class PaletteView implements View {

   private static final int MOST_ROWS = 10;
   private static final double GAP = 6;

   private final Palette palette;
   private final IconSet icons;
   private final Runnable returnFocus;
   private final Runnable afterRun;
   private final KeyChord shortcut;
   private final HBox box = new HBox();
   private final TextField field = new TextField();
   private final ListView<PaletteItem> list = new ListView<>();
   private final Layer layer = new Layer();

   public PaletteView(Palette palette, CommandRegistry registry, IconSet icons, Runnable returnFocus,
         Runnable afterRun) {
      this.palette = palette;
      this.icons = icons;
      this.returnFocus = returnFocus;
      this.afterRun = afterRun;
      Command command = registry.find(DefaultCommands.PALETTE).orElseThrow();
      registry.register(command.implemented(w -> true, w -> open()));
      shortcut = command.keys().getFirst();

      // Not reachable with Tab, which switches panels, nor focused when the window opens.
      field.setFocusTraversable(false);
      field.setPromptText("Search files or run a command");
      HBox.setHgrow(field, Priority.ALWAYS);
      Label keys = new Label(shortcut.display());
      keys.getStyleClass().add("shortcut");
      keys.setMinWidth(Region.USE_PREF_SIZE);
      box.getStyleClass().add("palette");
      box.getChildren().addAll(icons.icon("search", 16), field, keys);
      KeyRouter.keepKeys(box);
      KeyRouter.keepKeys(list);
      box.addEventFilter(MouseEvent.MOUSE_PRESSED, e -> open());
      box.addEventFilter(KeyEvent.KEY_PRESSED, this::pressed);
      field.textProperty().addListener((o, was, now) -> search());
      field.focusedProperty().addListener((o, was, now) -> focusChanged(now));

      list.getStyleClass().add("palette-results");
      list.setFocusTraversable(false);
      list.setCellFactory(v -> new Cell());
      list.setPlaceholder(new Label("Nothing found"));
      layer.setVisible(false);
   }

   @Override
   public Node node() {
      return box;
   }

   Node results() {
      return layer;
   }

   private void open() {
      if (!layer.isVisible()) {
         layer.setVisible(true);
         search();
         field.requestFocus();
      }
   }

   /// To be told of every press in the window: one outside the palette closes it, and still does what it does.
   void pressedAnywhere(MouseEvent event) {
      if (layer.isVisible() && !contains(event.getTarget())) {
         close();
      }
   }

   private boolean contains(Object target) {
      for (Node n = target instanceof Node node ? node : null; n != null; n = n.getParent()) {
         if (n == box || n == list) {
            return true;
         }
      }
      return false;
   }

   private void close() {
      hide();
      returnFocus.run();
   }

   private void hide() {
      layer.setVisible(false);
      field.clear();
      list.getItems().clear();
   }

   /// Focus that moved elsewhere in the window closes the palette; switching to another window does not.
   private void focusChanged(boolean focused) {
      if (!focused && layer.isVisible() && field.getScene().getFocusOwner() != field) {
         hide();
      }
   }

   private void search() {
      if (layer.isVisible()) {
         list.getItems().setAll(palette.search(field.getText()));
         select(0);
         layer.requestLayout();
      }
   }

   private void select(int index) {
      if (!list.getItems().isEmpty()) {
         list.getSelectionModel().clearAndSelect(index);
         list.scrollTo(Math.max(0, index - MOST_ROWS / 2));
      }
   }

   /// Moves the selection by one row, from either end to the other.
   private void step(int direction) {
      int size = list.getItems().size();
      if (size > 0) {
         select(Math.floorMod(list.getSelectionModel().getSelectedIndex() + direction, size));
      }
   }

   private void page(int direction) {
      int last = list.getItems().size() - 1;
      if (last >= 0) {
         select(Math.clamp(list.getSelectionModel().getSelectedIndex() + direction * MOST_ROWS, 0, last));
      }
   }

   private void pressed(KeyEvent event) {
      boolean handled = true;
      switch (event.getCode()) {
         case UP -> step(-1);
         case DOWN -> step(1);
         case PAGE_UP -> page(-1);
         case PAGE_DOWN -> page(1);
         case ENTER -> run(list.getSelectionModel().getSelectedItem());
         case ESCAPE -> close();
         case TAB -> { }
         default -> handled = closedByShortcut(event);
      }
      if (handled) {
         event.consume();
      }
   }

   private boolean closedByShortcut(KeyEvent event) {
      boolean same = KeyRouter.chord(event).equals(shortcut);
      if (same) {
         close();
      }
      return same;
   }

   /// Closes first, so that the command finds the keyboard where it would be without the palette.
   private void run(PaletteItem item) {
      if (item != null) {
         close();
         item.action().run();
         afterRun.run();
      }
   }

   /// Places the results under the search box, wherever the window's size puts that.
   private final class Layer extends Pane {

      Layer() {
         setPickOnBounds(false);
         setMinSize(0, 0);
         getChildren().add(list);
      }

      @Override
      protected void layoutChildren() {
         Bounds anchor = sceneToLocal(box.localToScene(box.getLayoutBounds()));
         double top = anchor.getMaxY() + GAP;
         int rows = Math.clamp(list.getItems().size(), 1, MOST_ROWS);
         double height = rows * list.getFixedCellSize() + list.snappedTopInset() + list.snappedBottomInset();
         list.resizeRelocate(anchor.getMinX(), top, anchor.getWidth(), Math.min(height, getHeight() - top - GAP));
      }
   }

   private final class Cell extends ListCell<PaletteItem> {

      private final Label name = new Label();
      private final Label hint = new Label();
      private final HBox row = new HBox();

      Cell() {
         name.setMaxWidth(Double.MAX_VALUE);
         HBox.setHgrow(name, Priority.ALWAYS);
         hint.getStyleClass().add("hint");
         hint.setTextOverrun(OverrunStyle.CENTER_ELLIPSIS);
         row.getStyleClass().add("palette-row");
         setPrefWidth(0);
         // Otherwise the list takes the keyboard, which closes the palette before the click arrives.
         addEventFilter(MouseEvent.MOUSE_PRESSED, MouseEvent::consume);
         setOnMouseClicked(this::clicked);
      }

      private void clicked(MouseEvent event) {
         if (event.getButton() == MouseButton.PRIMARY) {
            PaletteView.this.run(getItem());
         }
      }

      @Override
      protected void updateItem(PaletteItem item, boolean empty) {
         super.updateItem(item, empty);
         if (empty || item == null) {
            setGraphic(null);
            return;
         }
         name.setText(item.label());
         hint.setText(item.hint());
         row.getChildren().setAll(icons.icon(item.icon(), 16), name, hint);
         setGraphic(row);
      }
   }
}
