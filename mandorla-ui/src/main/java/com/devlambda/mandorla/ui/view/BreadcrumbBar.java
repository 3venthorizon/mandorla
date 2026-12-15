package com.devlambda.mandorla.ui.view;

import com.devlambda.mandorla.core.panel.PanelListener.Change;
import com.devlambda.mandorla.core.panel.PanelModel;
import com.devlambda.mandorla.ui.View;
import com.devlambda.mandorla.ui.icon.IconSet;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/// The path as clickable folders. When it is too long, the folders after the drive collapse into one `…` crumb,
/// which opens the deepest folder it hides.
public final class BreadcrumbBar implements View {

   private final PanelModel panel;
   private final IconSet icons;
   private final Node end;
   private final Region gap = new Region();
   private final HBox root = new HBox();
   private final List<Path> chain = new ArrayList<>();
   private final List<HBox> crumbs = new ArrayList<>();
   private HBox ellipsis;
   private Path hidden;

   /// `end` always stays visible at the far end.
   public BreadcrumbBar(PanelModel panel, IconSet icons, Node end) {
      this.panel = panel;
      this.icons = icons;
      this.end = end;
      HBox.setHgrow(gap, Priority.ALWAYS);
      root.getStyleClass().add("breadcrumb");
      root.setMinWidth(0);
      root.widthProperty().addListener((o, was, now) -> fit());
      panel.addListener(this::changed);
      rebuild();
   }

   @Override
   public Node node() {
      return root;
   }

   private void changed(PanelModel source, Change change) {
      if (change == Change.LOCATION) {
         rebuild();
      }
   }

   private void rebuild() {
      root.getChildren().clear();
      chain.clear();
      crumbs.clear();
      Path location = panel.location();
      if (location == null) {
         return;
      }
      root.getChildren().add(icons.icon("drive", 16));
      for (Path p = location; p != null; p = p.getParent()) {
         chain.addFirst(p);
      }
      for (int i = 0; i < chain.size(); i++) {
         Path path = chain.get(i);
         Button button = crumb(label(path), i == chain.size() - 1);
         button.setOnAction(e -> panel.navigate(path));
         crumbs.add(segment(button, i > 0));
      }
      Button more = crumb("…", false);
      more.setOnAction(e -> panel.navigate(hidden));
      ellipsis = segment(more, true);
      root.getChildren().addAll(crumbs);
      root.getChildren().add(2, ellipsis);
      root.getChildren().addAll(gap, end);
      fit();
   }

   private void fit() {
      if (root.getWidth() <= 0 || crumbs.isEmpty()) {
         return;
      }
      root.applyCss();
      crumbs.forEach(c -> show(c, true));
      show(ellipsis, false);
      for (int i = 1; i < crumbs.size() - 1 && root.prefWidth(-1) > root.getWidth(); i++) {
         show(ellipsis, true);
         show(crumbs.get(i), false);
         hidden = chain.get(i);
      }
   }

   private HBox segment(Button button, boolean separated) {
      HBox segment = new HBox(button);
      segment.getStyleClass().add("segment");
      if (separated) {
         segment.getChildren().addFirst(icons.icon("chevRight", 12));
      }
      return segment;
   }

   private static Button crumb(String text, boolean current) {
      Button button = new Button(text);
      button.getStyleClass().add("crumb");
      if (current) {
         button.getStyleClass().add("current");
      } else {
         button.setMinWidth(Region.USE_PREF_SIZE);
      }
      button.setFocusTraversable(false);
      return button;
   }

   private static void show(Node node, boolean visible) {
      node.setVisible(visible);
      node.setManaged(visible);
   }

   private static String label(Path path) {
      if (path.getFileName() != null) {
         return path.getFileName().toString();
      }
      String root = path.toString();
      return root.length() > 1 && (root.endsWith("\\") || root.endsWith("/")) ? root.substring(0, root.length() - 1)
            : root;
   }
}
