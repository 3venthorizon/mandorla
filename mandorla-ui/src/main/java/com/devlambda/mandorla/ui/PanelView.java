package com.devlambda.mandorla.ui;

import java.nio.file.FileSystems;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Function;

import com.devlambda.mandorla.core.fs.FsEntry;
import com.devlambda.mandorla.core.fs.Roots;
import com.devlambda.mandorla.core.fs.SortKey;
import com.devlambda.mandorla.core.panel.PanelChange;
import com.devlambda.mandorla.core.panel.PanelState;
import com.devlambda.mandorla.core.panel.Workspace;
import com.devlambda.mandorla.core.panel.Workspace.Side;

import javafx.application.Platform;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.event.Event;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.IndexedCell;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableColumn.SortType;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.skin.VirtualFlow;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;

/**
 * One file panel: drive menu and path bar on top, the entry table, and a footer. All behavior lives in
 * {@link PanelState}; this class only mirrors it into controls and forwards user input.
 */
public final class PanelView extends BorderPane {

   private static final String ACTIVE_STYLE_CLASS = "active";
   private static final String DIRECTORY_STYLE_CLASS = "directory";
   private static final String MARKED_STYLE_CLASS = "marked";
   private static final int SCROLL_CONTEXT_ROWS = 3;
   private static final String ERROR_STYLE_CLASS = "text-error";
   private static final double NAME_WIDTH = 320;
   private static final double SIZE_WIDTH = 90;
   private static final double MODIFIED_WIDTH = 140;

   private final Workspace workspace;
   private final Side side;
   private final PanelState panel;
   private final Runnable openAction;
   private final TableView<FsEntry> table = new TableView<>();
   private final TextField pathField = new TextField();
   private final MenuButton rootsButton = new MenuButton();
   private final Label footer = new Label();

   /** Set while this view changes the table itself, so the resulting events are not fed back into the state. */
   private boolean updating;

   public PanelView(Workspace workspace, Side side, Runnable openAction) {
      this.workspace = workspace;
      this.side = side;
      this.panel = workspace.panel(side);
      this.openAction = openAction;

      getStyleClass().add("panel-view");
      setTop(buildHeader());
      setCenter(buildTable());
      setBottom(buildFooter());

      panel.addListener((state, change) -> onChange(change));
      workspace.addActiveListener(active -> onActiveChanged());
      onActiveChanged();
      showSortColumn();
   }

   public void focusTable() {
      table.requestFocus();
   }

   public void focusPathField() {
      pathField.requestFocus();
      pathField.selectAll();
   }

   public void showRoots() {
      rootsButton.show();
   }

   private HBox buildHeader() {
      rootsButton.setFocusTraversable(false);
      rootsButton.setOnShowing(this::populateRoots);
      pathField.setFocusTraversable(false);
      pathField.setOnAction(event -> goToTypedPath());
      pathField.setOnKeyPressed(this::onPathKey);
      HBox.setHgrow(pathField, Priority.ALWAYS);

      HBox header = new HBox(rootsButton, pathField);
      header.getStyleClass().add("panel-header");
      header.setAlignment(Pos.CENTER_LEFT);
      header.setSpacing(8);

      return header;
   }

   private TableView<FsEntry> buildTable() {
      table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
      table.setSortPolicy(view -> true);
      table.setOnSort(this::onSort);
      table.setRowFactory(view -> new EntryRow());
      table.getColumns().addAll(List.of(
            column("Name", SortKey.NAME, NAME_WIDTH, FsEntry::name, false),
            column("Size", SortKey.SIZE, SIZE_WIDTH, EntryFormat::size, true),
            column("Modified", SortKey.MODIFIED, MODIFIED_WIDTH, entry -> EntryFormat.modified(entry.modified()),
                  false)));
      table.getSelectionModel().selectedItemProperty().addListener((observable, previous, entry) -> onSelected(entry));
      table.focusedProperty().addListener((observable, previous, focused) -> onFocusChanged(focused));

      return table;
   }

   private HBox buildFooter() {
      HBox box = new HBox(footer);
      box.getStyleClass().add("panel-footer");
      box.setPadding(new Insets(2, 8, 2, 8));

      return box;
   }

   private TableColumn<FsEntry, String> column(String title, SortKey key, double width,
         Function<FsEntry, String> text, boolean numeric) {
      TableColumn<FsEntry, String> column = new TableColumn<>(title);
      column.setUserData(key);
      column.setPrefWidth(width);
      column.setCellValueFactory(cell -> new ReadOnlyStringWrapper(text.apply(cell.getValue())));

      if (numeric) {
         column.getStyleClass().add("numeric");
      }

      return column;
   }

   private void onChange(PanelChange change) {
      switch (change) {
         case LOCATION -> showLocation();
         case ENTRIES -> showEntries();
         case CURSOR -> selectCursor();
         case MARKS -> showMarks();
         case SORT -> showSortColumn();
         case LOADING, ERROR, FILTER -> showFooter();
      }
   }

   private void showLocation() {
      panel.location().ifPresent(this::showLocation);
   }

   private void showLocation(Path location) {
      pathField.setText(location.toString());
      pathField.getStyleClass().remove(ERROR_STYLE_CLASS);
      Path root = location.getRoot();
      rootsButton.setText(root == null ? "" : root.toString());
   }

   private void showEntries() {
      updating = true;
      table.getItems().setAll(panel.entries());
      selectCursor();
      updating = false;
      showFooter();
   }

   private void selectCursor() {
      int index = cursorIndex();

      if (index >= 0 && table.getSelectionModel().getSelectedIndex() != index) {
         boolean wasUpdating = updating;
         updating = true;
         table.getSelectionModel().select(index);

         if (!isRowFullyVisible(index)) {
            table.scrollTo(Math.max(0, index - SCROLL_CONTEXT_ROWS));
         }

         updating = wasUpdating;
      }
   }

   private boolean isRowFullyVisible(int index) {
      if (table.lookup(".virtual-flow") instanceof VirtualFlow<?> flow) {
         IndexedCell<?> first = flow.getFirstVisibleCell();
         IndexedCell<?> last = flow.getLastVisibleCell();

         return first != null && last != null && index > first.getIndex() && index < last.getIndex();
      }

      return false;
   }

   private int cursorIndex() {
      Path cursor = panel.cursor().orElse(null);
      List<FsEntry> items = table.getItems();

      for (int i = 0; i < items.size(); i++) {
         if (items.get(i).path().equals(cursor)) {
            return i;
         }
      }

      return -1;
   }

   private void showMarks() {
      table.refresh();
      showFooter();
   }

   private void showFooter() {
      footer.getStyleClass().remove(ERROR_STYLE_CLASS);

      if (panel.loadError().isPresent()) {
         footer.setText(describe(panel.loadError().get()));
         footer.getStyleClass().add(ERROR_STYLE_CLASS);
      } else if (panel.loading()) {
         footer.setText("Loading...");
      } else if (!panel.marked().isEmpty()) {
         footer.setText(panel.marked().size() + " marked (" + EntryFormat.size(panel.markedSize()) + ") of "
               + panel.entries().size());
      } else {
         long folders = panel.entries().stream().filter(FsEntry::isDirectory).count();
         footer.setText(folders + " folders, " + (panel.entries().size() - folders) + " files");
      }
   }

   private String describe(Exception error) {
      String type = error.getClass().getSimpleName();
      String message = error.getMessage();

      return message == null ? type : message + " (" + type + ")";
   }

   /** Mirrors the state's sort into the table header arrows without triggering a sort of our own. */
   private void showSortColumn() {
      for (TableColumn<FsEntry, ?> column : table.getColumns()) {
         if (column.getUserData() == panel.sortKey()) {
            updating = true;
            column.setSortType(panel.ascending() ? SortType.ASCENDING : SortType.DESCENDING);
            table.getSortOrder().setAll(List.of(column));
            updating = false;
         }
      }
   }

   private void onSort(Event event) {
      if (updating) {
         return;
      }

      if (table.getSortOrder().isEmpty()) {
         // The header cycled to "unsorted"; the panel always has a sort, so put the arrow back.
         Platform.runLater(this::showSortColumn);
         return;
      }

      TableColumn<FsEntry, ?> column = table.getSortOrder().get(0);
      panel.setSort((SortKey) column.getUserData(), column.getSortType() == SortType.ASCENDING);
   }

   private void onSelected(FsEntry entry) {
      if (!updating && entry != null) {
         panel.setCursor(entry.path());
      }
   }

   private void onFocusChanged(boolean focused) {
      if (focused) {
         workspace.activate(side);
      }
   }

   private void onActiveChanged() {
      boolean active = workspace.activeSide() == side;
      getStyleClass().remove(ACTIVE_STYLE_CLASS);

      if (active) {
         getStyleClass().add(ACTIVE_STYLE_CLASS);
         table.requestFocus();
      }
   }

   private void populateRoots(Event event) {
      rootsButton.getItems().clear();

      for (Path root : Roots.of(FileSystems.getDefault())) {
         MenuItem item = new MenuItem(root.toString());
         item.setOnAction(action -> panel.navigate(root));
         rootsButton.getItems().add(item);
      }
   }

   private void goToTypedPath() {
      try {
         panel.navigate(FileSystems.getDefault().getPath(pathField.getText().trim()));
         table.requestFocus();
      } catch (InvalidPathException e) {
         pathField.getStyleClass().add(ERROR_STYLE_CLASS);
         footer.setText(e.getMessage());
      }
   }

   private void onPathKey(KeyEvent event) {
      if (event.getCode() == KeyCode.ESCAPE) {
         showLocation();
         table.requestFocus();
         event.consume();
      }
   }

   private final class EntryRow extends TableRow<FsEntry> {

      private EntryRow() {
         setOnMouseClicked(this::onClicked);
      }

      @Override
      protected void updateItem(FsEntry item, boolean empty) {
         super.updateItem(item, empty);
         getStyleClass().remove(DIRECTORY_STYLE_CLASS);
         getStyleClass().remove(MARKED_STYLE_CLASS);

         if (!empty && item != null && item.isDirectory()) {
            getStyleClass().add(DIRECTORY_STYLE_CLASS);
         }

         if (!empty && item != null && panel.isMarked(item.path())) {
            getStyleClass().add(MARKED_STYLE_CLASS);
         }
      }

      private void onClicked(MouseEvent event) {
         if (event.getButton() == MouseButton.PRIMARY && event.getClickCount() == 2 && !isEmpty()) {
            workspace.activate(side);
            panel.setCursor(getItem().path());
            openAction.run();
         }
      }
   }
}
