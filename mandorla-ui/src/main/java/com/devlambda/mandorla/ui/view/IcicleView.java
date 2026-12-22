package com.devlambda.mandorla.ui.view;

import com.devlambda.mandorla.core.stats.Icicle;
import com.devlambda.mandorla.core.stats.Icicle.Block;
import com.devlambda.mandorla.core.stats.Measures;
import com.devlambda.mandorla.core.stats.Statistics;
import com.devlambda.mandorla.ui.View;
import javafx.css.PseudoClass;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/// The folders below the panel's folder as an icicle, as in d3's partition, in the place of the folder tree while
/// the statistics take in subfolders: the folder on top, and two levels of folders below it in two columns, each
/// as high as its share of what the charts keep. A click picks a folder, which filters the panel to what it holds;
/// a double click opens it in the panel, and a click on the top block opens the folder above. Either way the
/// statistics count again what is below, keeping the boxes and the picks of the charts.
final class IcicleView implements View {

   private static final PseudoClass PICKED = PseudoClass.getPseudoClass("picked");
   private static final PseudoClass FADED = PseudoClass.getPseudoClass("faded");
   private static final PseudoClass TALL = PseudoClass.getPseudoClass("tall");
   private static final PseudoClass SELECTED = PseudoClass.getPseudoClass("selected");
   private static final double SWITCH = 30;
   private static final double TOP = 36;
   private static final double GAP = 2;
   /// Blocks at least this high show their size below the name.
   private static final double TALL_BLOCK = 34;
   private static final double NAMED_BLOCK = 18;

   private final Statistics statistics;
   private final Area area = new Area();
   private final Label bySize = new Label("Size");
   private final Label byItems = new Label("Items");
   private final HBox switcher = new HBox(bySize, byItems);
   private final Label without = new Label();
   private final List<Placed> placed = new ArrayList<>();
   private VBox top;

   IcicleView(Statistics statistics) {
      this.statistics = statistics;
      area.getStyleClass().add("icicle");
      area.setMinWidth(0);
      area.setPrefWidth(0);
      area.setMaxWidth(Double.MAX_VALUE);
      switcher.getStyleClass().add("icicle-switch");
      bySize.setOnMouseClicked(e -> statistics.setBySize(true));
      byItems.setOnMouseClicked(e -> statistics.setBySize(false));
      without.getStyleClass().add("icicle-without");
      without.setWrapText(true);
      statistics.addListener(this::refresh);
   }

   @Override
   public Node node() {
      return area;
   }

   boolean contains(Node node) {
      for (Node n = node; n != null; n = n.getParent()) {
         if (n == area) return true;
      }
      return false;
   }

   void refresh() {
      if (!area.isVisible()) return;
      placed.clear();
      List<Node> nodes = new ArrayList<>(List.of(switcher));
      bySize.pseudoClassStateChanged(SELECTED, statistics.bySize());
      byItems.pseudoClassStateChanged(SELECTED, !statistics.bySize());
      top = null;
      statistics.icicle().ifPresent(icicle -> build(icicle, nodes));
      nodes.add(without);
      area.show(nodes);
      area.requestLayout();
   }

   private void build(Icicle icicle, List<Node> nodes) {
      boolean size = statistics.bySize();
      Block root = icicle.root();
      Set<Path> picked = statistics.folders();
      top = block(root.name(), value(root.value(size), size), "icicle-top");
      Path parent = root.path().getParent();
      if (parent != null) {
         top.setOnMouseClicked(e -> statistics.openParent());
         String above = parent.getFileName() == null ? parent.toString() : parent.getFileName().toString();
         Tooltip.install(top, new Tooltip("Click to open " + above));
      }
      nodes.add(top);
      long total = root.value(size);
      if (total > 0) {
         double start = 0;
         for (Item item : items(root, size)) {
            double end = start + (double) item.value / total;
            nodes.add(place(item, 0, start, end, picked, size));
            if (item.block != null && item.value > 0) {
               double inner = start;
               for (Item child : items(item.block, size)) {
                  double to = inner + (end - start) * child.value / item.value;
                  nodes.add(place(child, 1, inner, to, picked, size));
                  inner = to;
               }
            }
            start = end;
         }
      }
      int count = icicle.without().size();
      without.setText(count == 0 ? "" : "+ " + icicle.without().getFirst()
            + (count > 1 ? " and " + (count - 1) + " more" : "") + ", with none");
   }

   /// The folders in `block`, then its own files, largest first.
   private static List<Item> items(Block block, boolean size) {
      List<Item> items = new ArrayList<>();
      block.children().forEach(c -> items.add(new Item(c, c.value(size), 0)));
      if (block.files() > 0) items.add(new Item(null, block.filesValue(size), block.files()));
      items.sort((a, b) -> Long.compare(b.value, a.value));
      Item files = items.stream().filter(i -> i.block == null).findFirst().orElse(null);
      // A folder's own files come last, so the folders keep their order.
      if (files != null) {
         items.remove(files);
         items.add(files);
      }
      return items;
   }

   private Node place(Item item, int level, double from, double to, Set<Path> picked, boolean size) {
      VBox node;
      if (item.block == null) {
         node = block(Measures.count(item.files, "file"), value(item.value, size), "icicle-files");
      } else {
         Block block = item.block;
         node = block(block.name(), value(item.value, size), "icicle-block");
         boolean on = picked.contains(block.path());
         node.pseudoClassStateChanged(PICKED, on);
         node.pseudoClassStateChanged(FADED, !picked.isEmpty() && !on);
         node.setOnMouseClicked(e -> clicked(block.path(), e));
         Tooltip.install(node, new Tooltip(block.name() + "  ·  " + Measures.size(block.bytes()) + "  ·  "
               + Measures.count(block.items(), "item")));
      }
      placed.add(new Placed(node, level, from, to));
      return node;
   }

   private static VBox block(String name, String value, String style) {
      Label nameLabel = new Label(name);
      nameLabel.getStyleClass().add("icicle-name");
      nameLabel.setMinWidth(0);
      Label valueLabel = new Label(value);
      valueLabel.getStyleClass().add("icicle-value");
      valueLabel.setMinWidth(0);
      VBox block = new VBox(nameLabel, valueLabel);
      block.getStyleClass().add(style);
      block.setMinSize(0, 0);
      return block;
   }

   private static String value(long value, boolean size) {
      return size ? Measures.size(value) : Measures.count(value, "item");
   }

   private void clicked(Path folder, MouseEvent event) {
      if (event.getButton() != MouseButton.PRIMARY) return;
      if (event.getClickCount() == 2) {
         statistics.open(folder);
         return;
      }
      Set<Path> picked = new HashSet<>(statistics.folders());
      if (event.isShiftDown()) {
         if (!picked.remove(folder)) picked.add(folder);
      } else {
         picked = picked.equals(Set.of(folder)) ? Set.of() : Set.of(folder);
      }
      statistics.setFolders(picked);
   }

   /// `block` is null for the files of a folder, of which there are `files`.
   private record Item(Block block, long value, long files) {
   }

   private record Placed(VBox node, int level, double from, double to) {
   }

   private final class Area extends Region {

      void show(List<Node> nodes) {
         getChildren().setAll(nodes);
      }

      @Override
      protected void layoutChildren() {
         double left = snappedLeftInset();
         double width = getWidth() - left - snappedRightInset();
         double y = snappedTopInset();
         switcher.resizeRelocate(left, y, width, SWITCH - 6);
         y += SWITCH;
         double withoutHeight = without.getText().isEmpty() ? 0 : without.prefHeight(width) + 6;
         double bottom = getHeight() - snappedBottomInset() - withoutHeight;
         without.resizeRelocate(left, bottom + 6, width, withoutHeight - 6);
         if (top == null) return;
         top.resizeRelocate(left, y, width, TOP);
         y += TOP + GAP;
         double height = Math.max(0, bottom - y);
         double column = (width - GAP) / 2;
         for (Placed p : placed) {
            double from = y + p.from * height;
            double blockHeight = (p.to - p.from) * height - GAP;
            boolean seen = blockHeight >= 2;
            p.node.setVisible(seen);
            if (!seen) continue;
            p.node.pseudoClassStateChanged(TALL, blockHeight >= TALL_BLOCK);
            p.node.getChildren().get(0).setVisible(blockHeight >= NAMED_BLOCK);
            p.node.getChildren().get(1).setVisible(blockHeight >= TALL_BLOCK);
            p.node.resizeRelocate(left + p.level * (column + GAP), from, column, blockHeight);
         }
      }
   }
}
