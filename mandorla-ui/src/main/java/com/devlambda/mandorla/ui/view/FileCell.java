package com.devlambda.mandorla.ui.view;

import com.devlambda.mandorla.core.fs.FileEntry;
import com.devlambda.mandorla.core.panel.PanelModel;
import com.devlambda.mandorla.ui.Formats;
import com.devlambda.mandorla.ui.icon.IconSet;
import javafx.css.PseudoClass;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;

final class FileCell extends ListCell<FileEntry> {

   private static final PseudoClass MARKED = PseudoClass.getPseudoClass("marked");
   private static final PseudoClass DIRECTORY = PseudoClass.getPseudoClass("directory");

   private final PanelModel panel;
   private final HBox row = new HBox();
   private final StackPane markZone = new StackPane();
   private final Node folderIcon;
   private final Node fileIcon;
   private final Label name = new Label();
   private final Label size = new Label();
   private final Label modified = new Label();

   FileCell(PanelModel panel, IconSet icons) {
      this.panel = panel;
      folderIcon = icons.icon("folder", 18);
      fileIcon = icons.icon("file", 18);
      Region markBar = new Region();
      markBar.getStyleClass().add("mark-bar");
      markZone.getStyleClass().add("mark-zone");
      markZone.getChildren().addAll(markBar, icons.icon("check", 12));
      name.getStyleClass().add("name");
      size.getStyleClass().addAll("meta", "size");
      modified.getStyleClass().addAll("meta", "modified");
      name.setMaxWidth(Double.MAX_VALUE);
      HBox.setHgrow(name, Priority.ALWAYS);
      HBox content = new HBox(folderIcon, fileIcon, name, size, modified);
      content.getStyleClass().add("file-content");
      HBox.setHgrow(content, Priority.ALWAYS);
      row.getStyleClass().add("file-row");
      row.getChildren().addAll(markZone, content);
      getStyleClass().add("file-cell");
      setText(null);
      // As wide as the list, so that a long name is shortened instead of pushing the other columns out of view.
      setPrefWidth(0);
   }

   /// Whether the event is on the strip left of the icon, where a plain click marks.
   boolean onMarkZone(MouseEvent event) {
      return !isEmpty() && event.getSceneX() <= markZone.localToScene(markZone.getLayoutBounds()).getMaxX();
   }

   @Override
   protected void updateItem(FileEntry entry, boolean empty) {
      super.updateItem(entry, empty);
      if (empty || entry == null) {
         setGraphic(null);
         pseudoClassStateChanged(MARKED, false);
         return;
      }
      folderIcon.setVisible(entry.directory());
      folderIcon.setManaged(entry.directory());
      fileIcon.setVisible(!entry.directory());
      fileIcon.setManaged(!entry.directory());
      name.setText(entry.name());
      size.setText(entry.directory() ? "" : Formats.size(entry.size()));
      modified.setText(Formats.date(entry.modified()));
      pseudoClassStateChanged(MARKED, panel.isMarked(entry));
      pseudoClassStateChanged(DIRECTORY, entry.directory());
      setGraphic(row);
   }
}
