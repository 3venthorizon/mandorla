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
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/// The folders below the panel's folder as an icicle, as in d3's partition, in the place of the folder tree while
/// the statistics take in subfolders: the folder on top, and two levels of folders below it in two columns, each
/// as high as its share of what the charts keep. A click picks a folder, which filters the panel to what it holds;
/// the pick shows at once, but filters only after the time for a double click, so that this does not wait for a
/// filter that nobody asked for. A double click opens the folder in the panel, and a click on the top block opens
/// the folder above. Either way the statistics count again what is below, keeping the boxes and the picks of the
/// charts.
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
   /// Kept from one update to the next: a block that is replaced between press and release gets no click.
   private Map<Key, Cell> cells = new HashMap<>();
   private final ClickDelay delay = new ClickDelay(this::pick);
   /// The picks not yet given to the statistics.
   private Pending pending;
   private Path lastClicked;
   private Drawn drawn;
   private Cell top;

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
      if (pending != null && !pending.current(statistics)) forget();
      if (!area.isVisible()) return;
      Icicle icicle = statistics.icicle().orElse(null);
      Set<Path> picked = pending == null ? Set.copyOf(statistics.folders()) : pending.picked;
      Drawn next = new Drawn(icicle, picked, statistics.bySize());
      if (next.same(drawn)) return;
      drawn = next;
      placed.clear();
      Map<Key, Cell> before = cells;
      cells = new HashMap<>();
      List<Node> nodes = new ArrayList<>(List.of(switcher));
      bySize.pseudoClassStateChanged(SELECTED, statistics.bySize());
      byItems.pseudoClassStateChanged(SELECTED, !statistics.bySize());
      top = null;
      without.setText("");
      if (icicle != null) build(icicle, picked, before, nodes);
      nodes.add(without);
      if (!area.getChildrenUnmodifiable().equals(nodes)) area.show(nodes);
      area.requestLayout();
   }

   private void build(Icicle icicle, Set<Path> picked, Map<Key, Cell> before, List<Node> nodes) {
      boolean size = statistics.bySize();
      Block root = icicle.root();
      top = cell(new Key(root.path(), Kind.TOP), before);
      top.show(root.name(), value(root.value(size), size));
      Path parent = root.path().getParent();
      if (parent != null) {
         top.setOnMouseClicked(e -> statistics.openParent());
         String above = parent.getFileName() == null ? parent.toString() : parent.getFileName().toString();
         top.tip("Click to open " + above);
      }
      nodes.add(top);
      long total = root.value(size);
      if (total > 0) {
         double start = 0;
         for (Item item : items(root, size)) {
            double end = start + (double) item.value / total;
            nodes.add(place(root, item, 0, start, end, picked, before));
            if (item.block != null && item.value > 0) {
               double inner = start;
               for (Item child : items(item.block, size)) {
                  double to = inner + (end - start) * child.value / item.value;
                  nodes.add(place(item.block, child, 1, inner, to, picked, before));
                  inner = to;
               }
            }
            start = end;
         }
      }
      without.setText(describe(icicle.without()));
   }

   /// `+ docs and 3 more, with none`.
   private static String describe(List<String> without) {
      if (without.isEmpty()) return "";
      String more = without.size() > 1 ? " and " + (without.size() - 1) + " more" : "";
      return "+ " + without.getFirst() + more + ", with none";
   }

   /// The folders in `block`, then its own files, largest first.
   private static List<Item> items(Block block, boolean size) {
      List<Item> items = new ArrayList<>();
      block.children().forEach(c -> items.add(new Item(c, c.value(size), 0)));
      if (block.files() > 0) items.add(new Item(null, block.filesValue(size), block.files()));
      items.sort((a, b) -> Long.compare(b.value, a.value));
      Item files = items.stream()
            .filter(i -> i.block == null)
            .findFirst()
            .orElse(null);
      // A folder's own files come last, so the folders keep their order.
      if (files != null) {
         items.remove(files);
         items.add(files);
      }
      return items;
   }

   private Node place(Block parent, Item item, int level, double from, double to, Set<Path> picked,
         Map<Key, Cell> before) {
      boolean size = statistics.bySize();
      Cell cell;
      if (item.block == null) {
         cell = cell(new Key(parent.path(), Kind.FILES), before);
         cell.show(Measures.count(item.files, "file"), value(item.value, size));
      } else {
         Block block = item.block;
         cell = cell(new Key(block.path(), Kind.FOLDER), before);
         cell.show(block.name(), value(item.value, size));
         boolean on = picked.contains(block.path());
         cell.pseudoClassStateChanged(PICKED, on);
         cell.pseudoClassStateChanged(FADED, !picked.isEmpty() && !on);
         cell.setOnMouseClicked(e -> clicked(block.path(), e));
         cell.tip(block.name() + "  ·  " + Measures.size(block.bytes()) + "  ·  "
               + Measures.count(block.items(), "item"));
      }
      placed.add(new Placed(cell, level, from, to));
      return cell;
   }

   private Cell cell(Key key, Map<Key, Cell> before) {
      Cell cell = before.get(key);
      if (cell == null) cell = new Cell(key.kind.style);
      cells.put(key, cell);
      return cell;
   }

   private static String value(long value, boolean size) {
      return size ? Measures.size(value) : Measures.count(value, "item");
   }

   private void clicked(Path folder, MouseEvent event) {
      if (event.getButton() != MouseButton.PRIMARY) return;
      // The toolkit takes two clicks for single ones if the window was busy between them.
      boolean second = folder.equals(lastClicked) && (pending != null || event.getClickCount() == 2);
      if (second) {
         forget();
         lastClicked = null;
         statistics.open(folder);
         refresh();
         return;
      }
      // The third click of three: the folder is open already.
      if (event.getClickCount() > 2) return;
      lastClicked = folder;
      Set<Path> picked = new HashSet<>(pending == null ? statistics.folders() : pending.picked);
      if (event.isShiftDown()) {
         if (!picked.remove(folder)) picked.add(folder);
      } else {
         picked = picked.equals(Set.of(folder)) ? Set.of() : Set.of(folder);
      }
      pending = new Pending(Set.copyOf(picked), Set.copyOf(statistics.folders()), statistics.panel().location());
      delay.start();
      refresh();
   }

   private void pick() {
      Set<Path> picked = pending.picked;
      pending = null;
      statistics.setFolders(picked);
      refresh();
   }

   private void forget() {
      delay.stop();
      pending = null;
   }

   /// `block` is null for the files of a folder, of which there are `files`.
   private record Item(Block block, long value, long files) {
   }

   private record Placed(Cell node, int level, double from, double to) {
   }

   private enum Kind {
      TOP("icicle-top"), FOLDER("icicle-block"), FILES("icicle-files");

      private final String style;

      Kind(String style) {
         this.style = style;
      }
   }

   /// `folder` is the one that a block of files lies in.
   private record Key(Path folder, Kind kind) {
   }

   private record Drawn(Icicle icicle, Set<Path> picked, boolean bySize) {

      boolean same(Drawn other) {
         return other != null && icicle == other.icicle && picked.equals(other.picked) && bySize == other.bySize;
      }
   }

   /// `before` and `location` are what the statistics had when the folders were clicked.
   private record Pending(Set<Path> picked, Set<Path> before, Path location) {

      /// Not once the filter was cleared or the panel went elsewhere.
      boolean current(Statistics statistics) {
         return statistics.deep() && before.equals(statistics.folders())
               && location.equals(statistics.panel().location());
      }
   }

   private static final class Cell extends VBox {

      private final Label name = new Label();
      private final Label value = new Label();
      private Tooltip tip;

      Cell(String style) {
         name.getStyleClass().add("icicle-name");
         name.setMinWidth(0);
         value.getStyleClass().add("icicle-value");
         value.setMinWidth(0);
         getChildren().addAll(name, value);
         getStyleClass().add(style);
         setMinSize(0, 0);
      }

      void show(String nextName, String nextValue) {
         name.setText(nextName);
         value.setText(nextValue);
      }

      void tip(String text) {
         if (tip == null) {
            tip = new Tooltip();
            Tooltip.install(this, tip);
         }
         tip.setText(text);
      }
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
            p.node.name.setVisible(blockHeight >= NAMED_BLOCK);
            p.node.value.setVisible(blockHeight >= TALL_BLOCK);
            p.node.resizeRelocate(left + p.level * (column + GAP), from, column, blockHeight);
         }
      }
   }
}
