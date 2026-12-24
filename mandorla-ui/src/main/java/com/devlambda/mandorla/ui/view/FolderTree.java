package com.devlambda.mandorla.ui.view;

import com.devlambda.mandorla.core.fs.FileEntry;
import com.devlambda.mandorla.core.panel.PanelListener.Change;
import com.devlambda.mandorla.core.panel.PanelModel;
import com.devlambda.mandorla.core.panel.Side;
import com.devlambda.mandorla.core.panel.Workspace;
import com.devlambda.mandorla.ui.View;
import com.devlambda.mandorla.ui.icon.IconSet;
import javafx.geometry.Bounds;
import javafx.geometry.Orientation;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollBar;
import javafx.scene.control.TreeCell;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

/// The folder tree beside a panel. Selecting a folder navigates the panel; navigating the panel reveals the folder.
public final class FolderTree implements View {

   private static final double SIDE_MARGIN = 24;

   private final PanelModel panel;
   private final Side side;
   private final Workspace workspace;
   private final IconSet icons;
   private final Executor io;
   private final Executor ui;
   private final TreeView<Path> tree = new TreeView<>();
   private boolean revealing;
   private long revealTicket;

   public FolderTree(PanelModel panel, Side side, Workspace workspace, IconSet icons, Executor io, Executor ui) {
      this.panel = panel;
      this.side = side;
      this.workspace = workspace;
      this.icons = icons;
      this.io = io;
      this.ui = ui;
      TreeItem<Path> root = new TreeItem<>();
      panel.source().roots().forEach(r -> root.getChildren().add(new FolderItem(r)));
      panel.source().onRootsChanged(this::updateRoots);
      tree.setRoot(root);
      tree.setShowRoot(false);
      tree.getStyleClass().add("folder-tree");
      tree.setCellFactory(v -> new FolderCell());
      tree.getSelectionModel().selectedItemProperty().addListener((o, was, now) -> selected(now));
      tree.focusedProperty().addListener((o, was, now) -> focused(now));
      panel.addListener(this::changed);
      for (Side each : Side.values()) {
         workspace.panel(each).addListener(this::listed);
      }
      workspace.onActiveChanged(s -> updateActive());
      updateActive();
   }

   @Override
   public Node node() {
      return tree;
   }

   public boolean contains(Node node) {
      for (Node n = node; n != null; n = n.getParent()) {
         if (n == tree) return true;
      }
      return false;
   }

   /// The other roots keep what is expanded below them.
   private void updateRoots() {
      Map<Path, TreeItem<Path>> known = new HashMap<>();
      tree.getRoot().getChildren().forEach(r -> known.put(r.getValue(), r));
      revealing = true;
      tree.getRoot().getChildren().setAll(
            panel.source().roots().stream()
                  .map(r -> known.getOrDefault(r, new FolderItem(r)))
                  .toList());
      revealing = false;
      if (panel.location() != null) reveal(panel.location());
   }

   private void changed(PanelModel source, Change change) {
      if (change == Change.LOCATION && panel.location() != null) reveal(panel.location());
   }

   /// Whatever either panel lists anew may have gained or lost folders. A filter changes what is shown only.
   private void listed(PanelModel source, Change change) {
      if (change == Change.ENTRIES && source.location() != null && !source.loading()
            && source.error().isEmpty() && source.filter().isEmpty()) {
         find(source.location()).ifPresent(FolderItem::reload);
      }
   }

   private Optional<FolderItem> find(Path folder) {
      TreeItem<Path> item = tree.getRoot();
      while (item != null && !folder.equals(item.getValue())) {
         item = item.getChildren().stream()
               .filter(child -> folder.startsWith(child.getValue()))
               .findFirst()
               .orElse(null);
      }
      return Optional.ofNullable((FolderItem) item);
   }

   private void selected(TreeItem<Path> item) {
      if (!revealing && item != null && item.getValue() != null && !item.getValue().equals(panel.location())) {
         workspace.activate(side);
         panel.navigate(item.getValue());
      }
   }

   private void focused(boolean focused) {
      if (focused) workspace.activate(side);
   }

   private void updateActive() {
      tree.getStyleClass().remove("active");
      if (workspace.activeSide() == side) tree.getStyleClass().add("active");
   }

   /// In an archive, the folder holding it.
   private void reveal(Path location) {
      long ticket = ++revealTicket;
      Path target = outside(location);
      tree.getRoot().getChildren().stream()
            .filter(item -> target.startsWith(item.getValue()))
            .findFirst()
            .ifPresent(item -> step((FolderItem) item, target, ticket));
   }

   private Path outside(Path location) {
      Path folder = location;
      Optional<Path> archive = panel.source().container(folder);
      while (archive.isPresent() && archive.get().getParent() != null) {
         folder = archive.get().getParent();
         archive = panel.source().container(folder);
      }
      return folder;
   }

   private void step(FolderItem item, Path target, long ticket) {
      if (ticket != revealTicket) return;
      if (item.getValue().equals(target)) {
         item.setExpanded(true);
         select(item);
      } else {
         item.load().thenRun(() -> descend(item, target, ticket));
      }
   }

   private void descend(FolderItem item, Path target, long ticket) {
      item.setExpanded(true);
      item.getChildren().stream()
            .filter(child -> target.startsWith(child.getValue()))
            .findFirst()
            .ifPresentOrElse(child -> step((FolderItem) child, target, ticket), () -> select(item));
   }

   private void select(TreeItem<Path> item) {
      revealing = true;
      tree.getSelectionModel().select(item);
      revealing = false;
      int row = tree.getRow(item);
      if (row >= 0) {
         tree.scrollTo(Math.max(0, row - 3));
         ui.execute(() -> scrollSideways(item));
      }
   }

   /// `scrollTo` is vertical only, so a deeply indented folder would stay out of view.
   private void scrollSideways(TreeItem<Path> item) {
      tree.applyCss();
      tree.layout();
      Optional<HBox> row = tree.lookupAll(".tree-cell").stream()
            .map(TreeCell.class::cast)
            .filter(c -> c.getTreeItem() == item && c.getGraphic() != null)
            .map(c -> (HBox) c.getGraphic())
            .findFirst();
      tree.lookupAll(".scroll-bar").stream()
            .map(ScrollBar.class::cast)
            .filter(b -> b.getOrientation() == Orientation.HORIZONTAL && b.isVisible())
            .findFirst()
            .ifPresent(bar -> row.ifPresent(r -> bringIntoView(r, bar)));
   }

   /// Measures the icon and the label, because the row itself is stretched to the width of the cell.
   private void bringIntoView(HBox row, ScrollBar bar) {
      double overRight = inTree(row.getChildren().getLast()).getMaxX() + SIDE_MARGIN - bar.getWidth();
      double overLeft = inTree(row.getChildren().getFirst()).getMinX() - SIDE_MARGIN;
      double shift = overLeft < 0 ? overLeft : Math.max(0, Math.min(overRight, overLeft));
      bar.setValue(Math.clamp(bar.getValue() + shift, bar.getMin(), Math.max(bar.getMin(), bar.getMax())));
   }

   private Bounds inTree(Node node) {
      return tree.sceneToLocal(node.localToScene(node.getLayoutBounds()));
   }

   private List<Path> folders(Path directory) {
      try {
         return panel.source().list(directory).stream()
               .filter(FileEntry::directory)
               .filter(e -> panel.showHidden() || !e.hidden())
               .map(FileEntry::path)
               .sorted(Comparator.comparing(p -> p.getFileName().toString(), String.CASE_INSENSITIVE_ORDER))
               .toList();
      } catch (IOException | RuntimeException e) {
         return List.of();
      }
   }

   /// Lists its sub-folders in the background the first time it is expanded or revealed.
   private final class FolderItem extends TreeItem<Path> {

      private CompletableFuture<Void> loaded;
      private boolean done;
      private long reloadTicket;

      FolderItem(Path path) {
         super(path);
         expandedProperty().addListener((o, was, now) -> expanded(now));
      }

      @Override
      public boolean isLeaf() {
         return done && getChildren().isEmpty();
      }

      CompletableFuture<Void> load() {
         if (loaded == null) {
            loaded = new CompletableFuture<>();
            io.execute(() -> listed(folders(getValue())));
         }
         return loaded;
      }

      void reload() {
         if (done) {
            long ticket = ++reloadTicket;
            io.execute(() -> relisted(folders(getValue()), ticket));
         }
      }

      private void relisted(List<Path> folders, long ticket) {
         ui.execute(() -> update(folders, ticket));
      }

      /// Keeps the items that stay, with everything expanded below them. Compares names as text, because paths on
      /// Windows are equal regardless of case and a rename may change only that.
      private void update(List<Path> folders, long ticket) {
         Map<String, TreeItem<Path>> known = new LinkedHashMap<>();
         getChildren().forEach(c -> known.put(c.getValue().toString(), c));
         List<String> names = folders.stream()
               .map(Path::toString)
               .toList();
         if (ticket != reloadTicket || names.equals(List.copyOf(known.keySet()))) return;
         TreeItem<Path> selected = tree.getSelectionModel().getSelectedItem();
         revealing = true;
         getChildren().setAll(
               folders.stream()
                     .map(f -> known.getOrDefault(f.toString(), new FolderItem(f)))
                     .toList());
         boolean kept = selected != null && tree.getRow(selected) >= 0;
         if (kept) tree.getSelectionModel().select(selected);
         revealing = false;
         if (!kept && panel.location() != null) reveal(panel.location());
      }

      private void expanded(boolean expanded) {
         if (expanded) load();
      }

      private void listed(List<Path> folders) {
         ui.execute(() -> apply(folders));
      }

      private void apply(List<Path> folders) {
         getChildren().setAll(
               folders.stream()
                     .map(FolderItem::new)
                     .toList());
         done = true;
         loaded.complete(null);
      }
   }

   private final class FolderCell extends TreeCell<Path> {

      private final Label label = new Label();

      FolderCell() {
         label.setMinWidth(Region.USE_PREF_SIZE);
      }

      @Override
      protected void updateItem(Path path, boolean empty) {
         super.updateItem(path, empty);
         setText(null);
         if (empty || path == null) {
            setGraphic(null);
            return;
         }
         boolean root = path.getParent() == null;
         label.setText(root ? panel.source().rootName(path) : path.getFileName().toString());
         String icon = "folder";
         if (root) icon = panel.source().remote(path) ? "server" : "drive";
         HBox box = new HBox(icons.icon(icon, 16), label);
         box.getStyleClass().add("tree-row");
         setGraphic(box);
      }
   }
}
