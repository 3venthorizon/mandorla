package com.devlambda.mandorla.ui.view;

import com.devlambda.mandorla.core.panel.PanelListener.Change;
import com.devlambda.mandorla.core.panel.PanelModel;
import com.devlambda.mandorla.ui.View;
import com.devlambda.mandorla.ui.icon.IconSet;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.layout.HBox;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/// The path as clickable folders: drive, then each folder down to the current one.
public final class BreadcrumbBar implements View {

   private final PanelModel panel;
   private final IconSet icons;
   private final HBox root = new HBox();

   public BreadcrumbBar(PanelModel panel, IconSet icons) {
      this.panel = panel;
      this.icons = icons;
      root.getStyleClass().add("breadcrumb");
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
      Path location = panel.location();
      if (location == null) {
         return;
      }
      root.getChildren().add(icons.icon("drive", 16));
      List<Path> chain = new ArrayList<>();
      for (Path p = location; p != null; p = p.getParent()) {
         chain.addFirst(p);
      }
      for (int i = 0; i < chain.size(); i++) {
         if (i > 0) {
            root.getChildren().add(icons.icon("chevRight", 12));
         }
         root.getChildren().add(crumb(chain.get(i), i == chain.size() - 1));
      }
   }

   private Button crumb(Path path, boolean current) {
      Button button = new Button(label(path));
      button.getStyleClass().add("crumb");
      if (current) {
         button.getStyleClass().add("current");
      }
      button.setFocusTraversable(false);
      button.setOnAction(e -> panel.navigate(path));
      return button;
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
