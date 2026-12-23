package com.devlambda.mandorla.ui.view;

import com.devlambda.mandorla.core.fs.FileEntry;
import com.devlambda.mandorla.core.fs.FileKind;
import com.devlambda.mandorla.core.fs.UnixAttributes;
import com.devlambda.mandorla.core.panel.PanelFilter;
import com.devlambda.mandorla.core.panel.PanelModel;
import com.devlambda.mandorla.ui.Formats;
import com.devlambda.mandorla.ui.icon.IconSet;
import javafx.beans.value.ObservableBooleanValue;
import javafx.css.PseudoClass;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.OverrunStyle;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;

import java.nio.file.Path;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;

final class FileCell extends ListCell<Row> {

   private static final PseudoClass MARKED = PseudoClass.getPseudoClass("marked");
   private static final PseudoClass DIRECTORY = PseudoClass.getPseudoClass("directory");
   private static final PseudoClass HEADER = PseudoClass.getPseudoClass("header");

   private final PanelModel panel;
   private final HBox row = new HBox();
   private final StackPane markZone = new StackPane();
   private final IconSet icons;
   private final StackPane iconSlot = new StackPane();
   private final Map<FileKind, Node> kindIcons = new EnumMap<>(FileKind.class);
   private final Label folder = new Label();
   private final Label name = new Label();
   private final Label size = new Label();
   private final Label modified = new Label();
   private final Label mode = new Label();
   private final Label owner = new Label();
   private final HBox header = new HBox();
   private final Label groupName = new Label();
   private final Label groupCount = new Label();

   FileCell(PanelModel panel, IconSet icons, ObservableBooleanValue showMode, ObservableBooleanValue showOwner) {
      this.panel = panel;
      this.icons = icons;
      iconSlot.getStyleClass().add("kind-icon");
      Region markBar = new Region();
      markBar.getStyleClass().add("mark-bar");
      markZone.getStyleClass().add("mark-zone");
      markZone.getChildren().addAll(markBar, icons.icon("check", 12));
      name.getStyleClass().add("name");
      folder.getStyleClass().add("folder-prefix");
      folder.setMinWidth(0);
      folder.setTextOverrun(OverrunStyle.LEADING_ELLIPSIS);
      size.getStyleClass().addAll("meta", "size");
      modified.getStyleClass().addAll("meta", "modified");
      mode.getStyleClass().addAll("meta", "mode");
      owner.getStyleClass().addAll("meta", "owner");
      PanelView.showWhen(mode, showMode);
      PanelView.showWhen(owner, showOwner);
      name.setMaxWidth(Double.MAX_VALUE);
      HBox.setHgrow(name, Priority.ALWAYS);
      HBox named = new HBox(folder, name);
      named.setMinWidth(0);
      named.setMaxWidth(Double.MAX_VALUE);
      HBox.setHgrow(named, Priority.ALWAYS);
      HBox content = new HBox(iconSlot, named, size, modified, mode, owner);
      content.getStyleClass().add("file-content");
      HBox.setHgrow(content, Priority.ALWAYS);
      row.getStyleClass().add("file-row");
      row.getChildren().addAll(markZone, content);
      groupName.getStyleClass().add("group-name");
      groupCount.getStyleClass().add("group-count");
      header.getStyleClass().add("group-header");
      header.getChildren().addAll(groupName, groupCount);
      getStyleClass().add("file-cell");
      setText(null);
      // As wide as the list, so that a long name is shortened instead of pushing the other columns out of view.
      setPrefWidth(0);
   }

   /// Whether the event is on the strip left of the icon, where a plain click marks.
   boolean onMarkZone(MouseEvent event) {
      return entry().isPresent() && event.getSceneX() <= markZone.localToScene(markZone.getLayoutBounds()).getMaxX();
   }

   /// Empty on a header and below the last row.
   Optional<FileEntry> entry() {
      return getItem() instanceof Row.Item item && !isEmpty() ? Optional.of(item.entry()) : Optional.empty();
   }

   /// The index of the entry among the panel's entries, or -1 where there is none.
   int entryIndex() {
      return getItem() instanceof Row.Item item && !isEmpty() ? item.index() : -1;
   }

   /// Where the entry lies below the panel's folder, as when subfolders are filtered: `2024/lisbon/`.
   private String inside(FileEntry entry) {
      Path parent = entry.path().getParent();
      Path location = panel.location();
      if (parent == null || location == null || parent.equals(location) || !parent.startsWith(location)) return "";
      return location.relativize(parent) + parent.getFileSystem().getSeparator();
   }

   @Override
   protected void updateItem(Row item, boolean empty) {
      super.updateItem(item, empty);
      pseudoClassStateChanged(HEADER, !empty && item instanceof Row.Header);
      switch (empty ? null : item) {
         case Row.Item entry -> show(entry.entry());
         case Row.Header group -> show(group);
         case null -> {
            setGraphic(null);
            pseudoClassStateChanged(MARKED, false);
         }
      }
   }

   private void show(Row.Header group) {
      groupName.setText(group.label());
      groupCount.setText(String.valueOf(group.count()));
      pseudoClassStateChanged(MARKED, false);
      pseudoClassStateChanged(DIRECTORY, false);
      setGraphic(header);
   }

   private void show(FileEntry entry) {
      Node icon = kindIcons.computeIfAbsent(FileKind.of(entry), k -> icons.icon(k.icon(), 18));
      if (iconSlot.getChildren().isEmpty() || iconSlot.getChildren().getFirst() != icon) {
         iconSlot.getChildren().setAll(icon);
      }
      name.setText(entry.name());
      String inside = inside(entry);
      folder.setText(inside);
      folder.setVisible(!inside.isEmpty());
      folder.setManaged(!inside.isEmpty());
      // Folders listed with all below them carry the size of what they hold.
      boolean sized = !entry.directory() || panel.filter().flatMap(PanelFilter::deep).isPresent();
      size.setText(sized ? Formats.size(entry.size()) : "");
      modified.setText(Formats.date(entry.modified()));
      mode.setText(entry.unix().map(UnixAttributes::symbolic).orElse(""));
      owner.setText(entry.unix().map(Formats::owner).orElse(""));
      pseudoClassStateChanged(MARKED, panel.isMarked(entry));
      pseudoClassStateChanged(DIRECTORY, entry.directory());
      setGraphic(row);
   }
}
