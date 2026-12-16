package com.devlambda.mandorla.ui.view;

import com.devlambda.mandorla.core.command.CommandRegistry;
import com.devlambda.mandorla.core.command.DefaultCommands;
import com.devlambda.mandorla.core.fs.FileEntry;
import com.devlambda.mandorla.core.panel.PanelListener.Change;
import com.devlambda.mandorla.core.panel.PanelModel;
import com.devlambda.mandorla.core.panel.Side;
import com.devlambda.mandorla.core.panel.Workspace;
import com.devlambda.mandorla.core.preview.Preview;
import com.devlambda.mandorla.core.preview.Previewer;
import com.devlambda.mandorla.ui.Formats;
import com.devlambda.mandorla.ui.icon.IconSet;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollBar;
import javafx.scene.image.Image;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.Executor;

/// Shows the entry under the active panel's cursor, over the list of the other panel.
public final class PreviewView {

   private final Workspace workspace;
   private final Previewer previewer;
   private final IconSet icons;
   private final Executor io;
   private final Executor ui;
   private final Map<Side, StackPane> slots = new EnumMap<>(Side.class);
   private final VBox root = new VBox();
   private final StackPane symbol = new StackPane();
   private final Label name = new Label();
   private final Label details = new Label();
   private final StackPane content = new StackPane();
   private final ReadOnlyBooleanWrapper open = new ReadOnlyBooleanWrapper();
   private FileEntry shown;
   private boolean loading;
   /// Counts openings, so that a file that never finishes loading cannot block the preview for good.
   private int opening;

   public PreviewView(Workspace workspace, CommandRegistry registry, Previewer previewer, IconSet icons, Executor io,
         Executor ui) {
      this.workspace = workspace;
      this.previewer = previewer;
      this.icons = icons;
      this.io = io;
      this.ui = ui;
      for (Side side : Side.values()) {
         StackPane slot = new StackPane();
         slot.setPickOnBounds(false);
         slot.setMinSize(0, 0);
         slots.put(side, slot);
         workspace.panel(side).addListener(this::panelChanged);
      }
      workspace.onActiveChanged(s -> place());
      registry.register(registry.find(DefaultCommands.VIEW).orElseThrow().implemented(w -> true, w -> toggle()));

      name.getStyleClass().add("preview-name");
      name.setMaxWidth(Double.MAX_VALUE);
      HBox.setHgrow(name, Priority.ALWAYS);
      details.getStyleClass().add("preview-details");
      details.setMinWidth(Label.USE_PREF_SIZE);
      Button close = new Button();
      close.setGraphic(icons.icon("close", 14));
      close.getStyleClass().add("preview-close");
      close.setFocusTraversable(false);
      close.setOnAction(e -> toggle());
      HBox header = new HBox(symbol, name, details, close);
      header.getStyleClass().add("preview-header");
      content.getStyleClass().add("preview-content");
      content.setMinSize(0, 0);
      VBox.setVgrow(content, Priority.ALWAYS);
      root.getStyleClass().add("preview");
      root.setMinSize(0, 0);
      root.getChildren().addAll(header, content);
   }

   /// The layer to put over the list of the panel on this side.
   Node slot(Side side) {
      return slots.get(side);
   }

   ReadOnlyBooleanProperty openProperty() {
      return open.getReadOnlyProperty();
   }

   private void toggle() {
      open.set(!open.get());
      opening++;
      loading = false;
      shown = null;
      symbol.getChildren().clear();
      name.setText("");
      details.setText("");
      content.getChildren().clear();
      place();
   }

   private void place() {
      slots.values().forEach(s -> s.getChildren().clear());
      if (open.get()) {
         slots.get(workspace.activeSide().opposite()).getChildren().add(root);
         load();
      }
   }

   private void panelChanged(PanelModel panel, Change change) {
      if (open.get() && panel == workspace.active() && (change == Change.CURSOR || change == Change.ENTRIES)) {
         load();
      }
   }

   private FileEntry wanted() {
      return workspace.active().cursorEntry().orElse(null);
   }

   /// Loads one entry at a time, so that moving quickly past large photos does not decode them all at once.
   private void load() {
      FileEntry entry = wanted();
      if (loading || Objects.equals(entry, shown)) {
         return;
      }
      if (entry == null) {
         show(null, null);
         return;
      }
      loading = true;
      int ticket = opening;
      io.execute(() -> read(entry, ticket));
   }

   private void read(FileEntry entry, int ticket) {
      Loaded loaded;
      try {
         loaded = decode(previewer.preview(entry));
      } catch (IOException | SecurityException e) {
         loaded = new Loaded(new Preview.None("Cannot be read"), null);
      } catch (OutOfMemoryError e) {
         loaded = new Loaded(new Preview.None("Too large to preview"), null);
      }
      Loaded result = loaded;
      ui.execute(() -> loaded(entry, result, ticket));
   }

   private static Loaded decode(Preview preview) {
      if (preview instanceof Preview.Picture(byte[] data, int rotation)) {
         Image image = new Image(new ByteArrayInputStream(data));
         return image.isError() ? new Loaded(new Preview.None("No preview"), null)
               : new Loaded(new Preview.Picture(new byte[0], rotation), image);
      }
      return new Loaded(preview, null);
   }

   private void loaded(FileEntry entry, Loaded result, int ticket) {
      if (ticket != opening) {
         return;
      }
      loading = false;
      if (entry.equals(wanted())) {
         show(entry, result);
      } else {
         load();
      }
   }

   private void show(FileEntry entry, Loaded loaded) {
      shown = entry;
      symbol.getChildren().clear();
      content.getChildren().clear();
      name.setText(entry == null ? "" : entry.name());
      details.setText("");
      if (entry == null) {
         return;
      }
      String icon = entry.directory() ? "folder" : "file";
      symbol.getChildren().add(icons.icon(icon, 18));
      String size = Formats.size(entry.size());
      switch (loaded.preview()) {
         case Preview.Text text -> present(text(text), size);
         case Preview.Picture picture -> showPicture(new PictureView(loaded.image(), picture.rotation()), size);
         case Preview.Folder folder -> present(message(icon, folder.entries() == 1 ? "1 item"
               : folder.entries() + " items"), "");
         case Preview.None none -> present(message(icon, none.reason()), size);
      }
   }

   private void showPicture(PictureView picture, String size) {
      present(picture, picture.dimensions() + " · " + size);
   }

   private void present(Node node, String detail) {
      content.getChildren().add(node);
      details.setText(detail);
   }

   private Node message(String icon, String text) {
      Label label = new Label(text);
      VBox box = new VBox(icons.icon(icon, 56), label);
      box.getStyleClass().add("preview-message");
      return box;
   }

   private static Node text(Preview.Text text) {
      ListView<String> lines = new ListView<>();
      lines.getStyleClass().add("preview-text");
      lines.setFocusTraversable(false);
      lines.getItems().setAll(text.lines());
      if (!text.complete()) {
         lines.getItems().add("…");
      }
      lines.addEventFilter(MouseEvent.MOUSE_PRESSED, PreviewView::keepFocus);
      return lines;
   }

   /// A list takes the keyboard when clicked, but the keys belong to the panel with the cursor.
   private static void keepFocus(MouseEvent event) {
      for (Node n = event.getTarget() instanceof Node node ? node : null; n != null; n = n.getParent()) {
         if (n instanceof ScrollBar) {
            return;
         }
      }
      event.consume();
   }

   /// `image` is null unless the preview is a picture.
   private record Loaded(Preview preview, Image image) {
   }
}
