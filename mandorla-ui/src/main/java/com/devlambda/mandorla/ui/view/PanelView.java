package com.devlambda.mandorla.ui.view;

import com.devlambda.mandorla.core.fs.FileEntry;
import com.devlambda.mandorla.core.fs.FileSource.Space;
import com.devlambda.mandorla.core.panel.Grouping;
import com.devlambda.mandorla.core.panel.PanelFilter;
import com.devlambda.mandorla.core.panel.PanelListener.Change;
import com.devlambda.mandorla.core.panel.PanelModel;
import com.devlambda.mandorla.core.panel.Side;
import com.devlambda.mandorla.core.panel.Sort;
import com.devlambda.mandorla.core.panel.Workspace;
import com.devlambda.mandorla.ui.Formats;
import com.devlambda.mandorla.ui.View;
import com.devlambda.mandorla.ui.icon.IconSet;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.value.ObservableBooleanValue;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.css.PseudoClass;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.Tooltip;
import javafx.scene.control.skin.VirtualFlow;
import javafx.scene.input.ContextMenuEvent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/// One panel: breadcrumb, column headers, the file list and a footer with marks and free space.
public final class PanelView implements View {

   private static final double ROW_HEIGHT = 30;
   private static final double NARROW = 380;
   /// Enough for the owner beside all other columns. With less room, the footer shows that of the entry at the cursor.
   private static final double WIDE = 620;
   private static final PseudoClass NARROW_STATE = PseudoClass.getPseudoClass("narrow");
   private static final PseudoClass GROUPED = PseudoClass.getPseudoClass("grouped");

   private final PanelModel panel;
   private final Side side;
   private final Workspace workspace;
   private final Runnable onOpen;
   private final IconSet icons;
   private final VBox root = new VBox();
   private final ObservableList<Row> items = FXCollections.observableArrayList();
   private final ListView<Row> list = new ListView<>(items);
   /// The row of each entry, by its index among the panel's entries.
   private int[] entryRows = new int[0];
   private final Label placeholder = new Label();
   private final Label nameHeader = new Label("Name");
   private final Label sizeHeader = new Label("Size");
   private final Label modifiedHeader = new Label("Modified");
   private final Label modeHeader = new Label("Mode");
   private final Label ownerHeader = new Label("Owner");
   private final Button groupButton = new Button();
   private final BooleanProperty showMode = new SimpleBooleanProperty();
   private final BooleanProperty showOwner = new SimpleBooleanProperty();
   private final Label cursorOwner = new Label();
   private final Node markIcon;
   private final Label summary = new Label();
   private final Region diskUsed = new Region();
   private final Label free = new Label();
   private final StackPane disk = new StackPane();
   private final Node lock;
   private final HBox filterBar = new HBox();
   private final Label filterCount = new Label();
   private final Label filterText = new Label();
   private Runnable clearFilter = () -> { };
   private final BreadcrumbBar path;
   private final Node deleteZone;
   private boolean syncing;
   /// The entry last chosen with a plain click, which Ctrl+click on another one then includes.
   private FileEntry clicked;
   private RowDrags drags;
   /// The row of a right press, which is marked when the button is let go without dragging.
   private int rightPressed = -1;

   /// `onOpen` runs when an entry is double-clicked, so opening goes through the same command as Enter.
   /// `pathEnd` stands at the end of the path bar. `overlay` lies over the
   /// file list and its column titles, so that whatever appears in it moves nothing.
   public PanelView(PanelModel panel, Side side, Workspace workspace, IconSet icons, Node pathEnd, Node overlay,
         Runnable onOpen) {
      this.panel = panel;
      this.side = side;
      this.workspace = workspace;
      this.onOpen = onOpen;
      this.icons = icons;
      markIcon = icons.icon("check", 14);
      lock = icons.icon("lock", 12);
      root.getStyleClass().add("panel-view");
      root.widthProperty().addListener((o, was, now) -> fitColumns());

      list.getStyleClass().add("file-list");
      list.setFixedCellSize(ROW_HEIGHT);
      list.setCellFactory(v -> cell(icons));
      list.setPlaceholder(placeholder);
      placeholder.getStyleClass().add("placeholder");
      list.getSelectionModel().selectedIndexProperty().addListener((o, was, now) -> selected(now.intValue()));
      list.addEventFilter(KeyEvent.KEY_PRESSED, this::markPage);
      list.addEventFilter(KeyEvent.KEY_PRESSED, this::moveCursor);
      list.focusedProperty().addListener((o, was, now) -> focused(now));
      VBox.setVgrow(list, Priority.ALWAYS);
      deleteZone = deleteZone(icons);
      StackPane content = new StackPane(new VBox(columns(), filterBar(icons), list), overlay, deleteZone);
      VBox.setVgrow(content, Priority.ALWAYS);

      path = new BreadcrumbBar(panel, icons, pathEnd, this::use);
      root.getChildren().addAll(path.node(), content, footer());
      panel.addListener(this::changed);
      workspace.onActiveChanged(s -> updateActive());
      updateActive();
   }

   @Override
   public Node node() {
      return root;
   }

   public void focus() {
      list.requestFocus();
   }

   public void editPath() {
      path.edit();
   }

   public boolean contains(Node node) {
      for (Node n = node; n != null; n = n.getParent()) {
         if (n == root) return true;
      }
      return false;
   }

   /// Runs when the × of the filter bar is clicked.
   void setOnClearFilter(Runnable action) {
      clearFilter = action;
   }

   void setDrags(RowDrags drags) {
      this.drags = drags;
   }

   /// Shown while files of this panel are dragged.
   void showDeleteZone(boolean show) {
      deleteZone.setVisible(show);
   }

   void setDeleteArmed(boolean armed) {
      deleteZone.getStyleClass().remove("armed");
      if (armed) deleteZone.getStyleClass().add("armed");
   }

   boolean deleteZoneContains(double sceneX, double sceneY) {
      return deleteZone.isVisible() && containsScene(deleteZone, sceneX, sceneY);
   }

   void setDropTarget(boolean target) {
      root.getStyleClass().remove("drop-target");
      if (target) root.getStyleClass().add("drop-target");
   }

   boolean containsScene(double sceneX, double sceneY) {
      return containsScene(root, sceneX, sceneY);
   }

   private static boolean containsScene(Node node, double sceneX, double sceneY) {
      return node.localToScene(node.getLayoutBounds()).contains(sceneX, sceneY);
   }

   private Node deleteZone(IconSet icons) {
      Label label = new Label("Drop to delete", icons.icon("trash", 18));
      HBox zone = new HBox(label);
      zone.getStyleClass().add("delete-zone");
      zone.setMaxHeight(Region.USE_PREF_SIZE);
      zone.setMouseTransparent(true);
      zone.setVisible(false);
      StackPane.setAlignment(zone, Pos.BOTTOM_CENTER);
      return zone;
   }

   private ListCell<Row> cell(IconSet icons) {
      FileCell cell = new FileCell(panel, icons, showMode, showOwner);
      cell.addEventFilter(MouseEvent.MOUSE_PRESSED, e -> pressed(cell, e));
      cell.addEventFilter(MouseEvent.MOUSE_DRAGGED, this::dragged);
      cell.addEventFilter(MouseEvent.MOUSE_RELEASED, this::released);
      cell.addEventFilter(MouseEvent.MOUSE_CLICKED, e -> clickedCell(cell, e));
      return cell;
   }

   private void pressed(FileCell cell, MouseEvent event) {
      rightPressed = -1;
      if (cell.isEmpty()) return;
      if (cell.entry().isEmpty()) {
         // A group's header takes neither the cursor nor marks.
         event.consume();
         focus();
         return;
      }
      if (event.getButton() == MouseButton.SECONDARY) {
         // Marks when released without dragging: a drag moves instead.
         event.consume();
         focus();
         rightPressed = cell.entryIndex();
         if (drags != null) drags.pressed(side, cell.entry().orElseThrow(), event);
         return;
      }
      if (event.getButton() != MouseButton.PRIMARY) return;
      if (isMarking(cell, event)) {
         // The list would handle these clicks as its own selection.
         event.consume();
         focus();
         mark(cell, event);
      } else {
         clicked = cell.entry().orElseThrow();
         if (drags != null) drags.pressed(side, cell.entry().orElseThrow(), event);
      }
   }

   private void dragged(MouseEvent event) {
      if (drags != null) drags.dragged(event);
   }

   private void released(MouseEvent event) {
      boolean dropped = drags != null && drags.released(event);
      if (event.getButton() != MouseButton.SECONDARY) return;
      event.consume();
      if (!dropped && rightPressed >= 0) panel.toggleMark(rightPressed);
      rightPressed = -1;
   }

   private void mark(FileCell cell, MouseEvent event) {
      boolean addClicked = event.isShortcutDown() && clicked != null && clicked != cell.entry().orElse(null)
            && panel.markedEntries().isEmpty() && panel.cursorEntry().filter(e -> e == clicked).isPresent();
      clicked = null;
      if (event.isShiftDown()) {
         panel.extendMarks(cell.entryIndex());
         return;
      }
      if (addClicked) panel.toggleMark(panel.cursor());
      panel.toggleMark(cell.entryIndex());
   }

   private void clickedCell(FileCell cell, MouseEvent event) {
      if (event.getButton() == MouseButton.PRIMARY && event.getClickCount() == 2 && cell.entry().isPresent()
            && !isMarking(cell, event)) {
         onOpen.run();
      }
   }

   private static boolean isMarking(FileCell cell, MouseEvent event) {
      return event.isShiftDown() || event.isShortcutDown() || cell.onMarkZone(event);
   }

   private void markPage(KeyEvent event) {
      int direction = 0;
      if (event.getCode() == KeyCode.PAGE_DOWN) direction = 1;
      else if (event.getCode() == KeyCode.PAGE_UP) direction = -1;
      if (direction != 0 && event.isShiftDown()) {
         event.consume();
         panel.extendMarks(panel.cursor() + direction * pageRows());
      }
   }

   /// The list moves the cursor itself, in rows, where the headers of groups would take it.
   private void moveCursor(KeyEvent event) {
      if (event.isShiftDown() || event.isShortcutDown() || event.isAltDown() || panel.entries().isEmpty()) return;
      int cursor = panel.cursor();
      int target = switch (event.getCode()) {
         case UP -> cursor - 1;
         case DOWN -> cursor + 1;
         case PAGE_UP -> cursor - pageRows();
         case PAGE_DOWN -> cursor + pageRows();
         case HOME -> 0;
         case END -> panel.entries().size() - 1;
         default -> Integer.MIN_VALUE;
      };
      if (target == Integer.MIN_VALUE) return;
      event.consume();
      panel.setCursor(Math.clamp(target, 0, panel.entries().size() - 1));
   }

   private int pageRows() {
      return Math.max(1, (int) (list.getHeight() / ROW_HEIGHT) - 1);
   }

   private HBox columns() {
      Region markSpace = new Region();
      markSpace.getStyleClass().add("mark-space");
      groupButton.setGraphic(icons.icon("groups", 14));
      groupButton.getStyleClass().add("group-button");
      groupButton.setFocusTraversable(false);
      groupButton.setTooltip(new Tooltip());
      groupButton.setOnAction(e -> groupMenu());
      nameHeader.getStyleClass().addAll("column", "name");
      sizeHeader.getStyleClass().addAll("column", "size");
      modifiedHeader.getStyleClass().addAll("column", "modified");
      nameHeader.setMaxWidth(Double.MAX_VALUE);
      HBox.setHgrow(nameHeader, Priority.ALWAYS);
      modeHeader.getStyleClass().addAll("column", "mode");
      ownerHeader.getStyleClass().addAll("column", "owner");
      sortsBy(nameHeader, Sort.Key.NAME, "Sort by name");
      sortsBy(sizeHeader, Sort.Key.SIZE, "Sort by size");
      sortsBy(modifiedHeader, Sort.Key.MODIFIED, "Sort by modified date");
      sortsBy(modeHeader, Sort.Key.MODE, "Sort by mode");
      sortsBy(ownerHeader, Sort.Key.OWNER, "Sort by owner");
      showWhen(modeHeader, showMode);
      showWhen(ownerHeader, showOwner);
      HBox columns = new HBox(markSpace, groupButton, nameHeader, sizeHeader, modifiedHeader, modeHeader,
            ownerHeader);
      columns.getStyleClass().add("columns");
      return columns;
   }

   /// Hidden, it takes no room.
   static void showWhen(Node node, ObservableBooleanValue condition) {
      node.visibleProperty().bind(condition);
      node.managedProperty().bind(condition);
   }

   private void fitColumns() {
      boolean narrow = root.getWidth() < NARROW;
      root.pseudoClassStateChanged(NARROW_STATE, narrow);
      showMode.set(panel.hasUnixAttributes() && !narrow);
      showOwner.set(panel.hasUnixAttributes() && root.getWidth() >= WIDE);
      updateCursorOwner();
   }

   private void updateCursorOwner() {
      boolean hidden = showMode.get() && !showOwner.get();
      cursorOwner.setText(hidden ? panel.cursorEntry().flatMap(FileEntry::unix).map(Formats::owner).orElse("") : "");
   }

   private HBox footer() {
      summary.getStyleClass().add("summary");
      Region spacer = new Region();
      HBox.setHgrow(spacer, Priority.ALWAYS);
      Region track = new Region();
      track.getStyleClass().add("disk-track");
      diskUsed.getStyleClass().add("disk-used");
      disk.getChildren().setAll(track, diskUsed);
      disk.getStyleClass().add("disk");
      StackPane.setAlignment(diskUsed, Pos.CENTER_LEFT);
      cursorOwner.getStyleClass().add("cursor-owner");
      free.getStyleClass().add("free");
      HBox footer = new HBox(markIcon, summary, cursorOwner, spacer, disk, free);
      footer.getStyleClass().add("panel-footer");
      return footer;
   }

   private HBox filterBar(IconSet icons) {
      filterCount.getStyleClass().add("filter-count");
      filterCount.setMinWidth(Label.USE_PREF_SIZE);
      filterText.getStyleClass().add("filter-text");
      filterText.setMinWidth(0);
      filterText.setMaxWidth(Double.MAX_VALUE);
      HBox.setHgrow(filterText, Priority.ALWAYS);
      Button clear = new Button();
      clear.setGraphic(icons.icon("close", 12));
      clear.getStyleClass().add("filter-clear");
      clear.setFocusTraversable(false);
      clear.setTooltip(new Tooltip("Clear the filter"));
      clear.setOnAction(e -> clearFilter.run());
      filterBar.getChildren().addAll(icons.icon("chart", 14), filterCount, filterText, clear);
      filterBar.getStyleClass().add("filter-bar");
      filterBar.setVisible(false);
      filterBar.setManaged(false);
      return filterBar;
   }

   private void filter() {
      boolean filtered = panel.filter().isPresent();
      filterBar.setVisible(filtered);
      filterBar.setManaged(filtered);
      filterCount.setText(String.format(Locale.ENGLISH, "%,d of %,d", panel.entries().size(), panel.unfilteredCount()));
      filterText.setText(panel.filter().map(PanelFilter::description).orElse(""));
   }

   /// A click sorts by the column, or turns the order round; the right button offers the sort and the groups.
   private void sortsBy(Label header, Sort.Key key, String sortLabel) {
      header.setOnMouseClicked(e -> sortClicked(e, key));
      header.setOnContextMenuRequested(e -> headerMenu(e, header, key, sortLabel));
   }

   private void sortClicked(MouseEvent event, Sort.Key key) {
      if (event.getButton() != MouseButton.PRIMARY) return;
      panel.setSort(panel.sort().toggled(key));
      use();
   }

   private void headerMenu(ContextMenuEvent event, Label header, Sort.Key key, String sortLabel) {
      event.consume();
      ContextMenu menu = new ContextMenu();
      menu.getItems().add(choice(sortLabel, panel.sort().key() == key, () -> sortOn(key)));
      menu.getItems().add(new SeparatorMenuItem());
      menu.getItems().addAll(groupChoices());
      menu.show(header, event.getScreenX(), event.getScreenY());
   }

   private void groupMenu() {
      ContextMenu menu = new ContextMenu();
      menu.getItems().addAll(groupChoices());
      menu.show(groupButton, javafx.geometry.Side.BOTTOM, 0, 2);
   }

   private void sortOn(Sort.Key key) {
      if (panel.sort().key() != key) panel.setSort(panel.sort().toggled(key));
      use();
   }

   private List<MenuItem> groupChoices() {
      List<MenuItem> choices = new ArrayList<>();
      for (Grouping grouping : Grouping.values()) {
         String text = grouping == Grouping.NONE ? "No groups" : "Group by " + groupName(grouping);
         choices.add(choice(text, panel.grouping() == grouping, () -> groupBy(grouping)));
      }
      return choices;
   }

   private void groupBy(Grouping grouping) {
      panel.setGrouping(grouping);
      use();
   }

   private static String groupName(Grouping grouping) {
      return grouping == Grouping.MODIFIED ? "modified date" : grouping.label().toLowerCase(Locale.ENGLISH);
   }

   /// The chosen one carries a check; the others keep its room, so that the texts line up.
   private MenuItem choice(String text, boolean chosen, Runnable action) {
      StackPane mark = new StackPane();
      mark.getStyleClass().add("menu-check");
      if (chosen) mark.getChildren().add(icons.icon("check", 12));
      MenuItem item = new MenuItem(text, mark);
      item.setOnAction(e -> action.run());
      return item;
   }

   private void updateGroupButton() {
      boolean grouped = panel.grouping() != Grouping.NONE;
      groupButton.pseudoClassStateChanged(GROUPED, grouped);
      groupButton.getTooltip().setText(grouped ? "Grouped by " + groupName(panel.grouping()) : "Group");
   }

   private void use() {
      workspace.activate(side);
      focus();
   }

   private void changed(PanelModel source, Change change) {
      switch (change) {
         case LOCATION -> location();
         case ENTRIES -> entries();
         case CURSOR -> cursor();
         case MARKS -> marks();
         case FILTER -> filter();
      }
   }

   private void location() {
      if (panel.loading()) placeholder.setText("");
      else placeholder.setText(panel.error().orElse("This folder is empty"));
      Optional<Space> space = panel.space();
      // Archives tell no free space, as nothing can be put in them, and neither do FTP servers.
      boolean readOnly = panel.readOnly();
      free.setText(readOnly ? "Read-only archive" : space.map(s -> Formats.size(s.free()) + " free").orElse(""));
      free.setGraphic(readOnly ? lock : null);
      disk.setVisible(space.isPresent());
      disk.setManaged(space.isPresent());
      diskUsed.setMaxWidth(space.map(s -> 80 * s.usedFraction()).orElse(0.0));
   }

   private void entries() {
      List<FileEntry> entries = panel.entries();
      List<Row> built = new ArrayList<>(entries.size() + panel.groups().size());
      entryRows = new int[entries.size()];
      List<Grouping.Run> groups = panel.groups();
      if (groups.isEmpty()) groups = List.of(new Grouping.Run("", 0, entries.size()));
      for (Grouping.Run group : groups) {
         if (!panel.groups().isEmpty()) built.add(new Row.Header(group.label(), group.count()));
         for (int i = group.start(); i < group.start() + group.count(); i++) {
            entryRows[i] = built.size();
            built.add(new Row.Item(entries.get(i), i));
         }
      }
      syncing = true;
      items.setAll(built);
      syncing = false;
      filter();
      fitColumns();
      updateHeaders();
      updateGroupButton();
   }

   private void cursor() {
      updateCursorOwner();
      int index = panel.cursor();
      int row = index >= 0 && index < entryRows.length ? entryRows[index] : -1;
      if (list.getSelectionModel().getSelectedIndex() != row) {
         syncing = true;
         if (row < 0) {
            list.getSelectionModel().clearSelection();
         } else {
            list.getSelectionModel().clearAndSelect(row);
            list.getFocusModel().focus(row);
         }
         syncing = false;
      }
      if (row >= 0 && list.lookup(".virtual-flow") instanceof VirtualFlow<?> flow) {
         // The first of a group brings its header into view too.
         if (row > 0 && items.get(row - 1) instanceof Row.Header) flow.scrollTo(row - 1);
         flow.scrollTo(row);
      }
   }

   private void marks() {
      list.refresh();
      int count = panel.markedEntries().size();
      boolean any = count > 0;
      markIcon.setVisible(any);
      markIcon.setManaged(any);
      if (any) {
         // The size of a folder is unknown, so a total including one would be wrong.
         boolean sized = panel.markedEntries().stream()
               .noneMatch(FileEntry::directory);
         summary.setText(count + " marked" + (sized ? " · " + Formats.size(panel.markedSize()) : ""));
      } else {
         summary.setText(panel.entries().size() + (panel.entries().size() == 1 ? " item" : " items"));
      }
      summary.getStyleClass().remove("has-marks");
      if (any) summary.getStyleClass().add("has-marks");
   }

   private void selected(int row) {
      if (syncing || row < 0 || row >= items.size()) return;
      if (items.get(row) instanceof Row.Item item) panel.setCursor(item.index());
      else cursor();
   }

   private void focused(boolean focused) {
      if (focused) workspace.activate(side);
   }

   private void updateActive() {
      root.getStyleClass().remove("active");
      if (workspace.activeSide() == side) root.getStyleClass().add("active");
   }

   private void updateHeaders() {
      Sort sort = panel.sort();
      String arrow = sort.ascending() ? "  ▲" : "  ▼";
      nameHeader.setText("Name" + (sort.key() == Sort.Key.NAME ? arrow : ""));
      sizeHeader.setText("Size" + (sort.key() == Sort.Key.SIZE ? arrow : ""));
      modifiedHeader.setText("Modified" + (sort.key() == Sort.Key.MODIFIED ? arrow : ""));
      modeHeader.setText("Mode" + (sort.key() == Sort.Key.MODE ? arrow : ""));
      ownerHeader.setText("Owner" + (sort.key() == Sort.Key.OWNER ? arrow : ""));
   }
}
