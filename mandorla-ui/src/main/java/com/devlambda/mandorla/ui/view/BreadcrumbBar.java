package com.devlambda.mandorla.ui.view;

import com.devlambda.mandorla.core.panel.PanelListener.Change;
import com.devlambda.mandorla.core.panel.PanelModel;
import com.devlambda.mandorla.ui.View;
import com.devlambda.mandorla.ui.icon.IconSet;
import javafx.css.PseudoClass;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/// The path as clickable folders. When it is too long, the folders after the drive collapse into one `…` crumb,
/// which opens the deepest folder it hides. Clicking beside the folders turns the path into text to type another.
public final class BreadcrumbBar implements View {

   private static final PseudoClass ERROR = PseudoClass.getPseudoClass("error");

   private final PanelModel panel;
   private final IconSet icons;
   private final Node end;
   private final Runnable onUse;
   private final Region gap = new Region();
   private final HBox root = new HBox();
   private final TextField field = new TextField();
   private final Label error = new Label();
   private final List<Path> chain = new ArrayList<>();
   private final List<HBox> crumbs = new ArrayList<>();
   private HBox ellipsis;
   private Path hidden;
   private boolean editing;

   /// `end` always stays visible at the far end. `onUse` runs before the bar acts on its panel, to make that the
   /// active one.
   public BreadcrumbBar(PanelModel panel, IconSet icons, Node end, Runnable onUse) {
      this.panel = panel;
      this.icons = icons;
      this.end = end;
      this.onUse = onUse;
      HBox.setHgrow(gap, Priority.ALWAYS);
      gap.setCursor(Cursor.TEXT);
      gap.setOnMouseClicked(this::gapClicked);
      field.getStyleClass().add("path-field");
      HBox.setHgrow(field, Priority.ALWAYS);
      field.addEventHandler(KeyEvent.KEY_PRESSED, this::typed);
      field.focusedProperty().addListener((o, was, now) -> fieldFocused(now));
      field.textProperty().addListener((o, was, now) -> showError(""));
      error.getStyleClass().add("path-error");
      error.setMinWidth(Region.USE_PREF_SIZE);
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

   /// Shows the path as text, all of it selected, to type another.
   public void edit() {
      if (panel.location() == null) return;
      if (!editing) {
         editing = true;
         Node drive = root.getChildren().getFirst();
         root.getChildren().setAll(drive, field, error, end);
         field.setText(panel.location().toString());
      }
      field.requestFocus();
      field.selectAll();
   }

   private void gapClicked(MouseEvent event) {
      if (event.getButton() != MouseButton.PRIMARY) return;
      onUse.run();
      edit();
   }

   private void typed(KeyEvent event) {
      switch (event.getCode()) {
         case ENTER -> panel.goTo(field.getText(), this::done, this::showError);
         case ESCAPE -> done();
         default -> {
            return;
         }
      }
      event.consume();
   }

   private void done() {
      stopEditing();
      onUse.run();
   }

   private void fieldFocused(boolean focused) {
      if (!focused) stopEditing();
   }

   private void stopEditing() {
      if (!editing) return;
      editing = false;
      rebuild();
   }

   private void showError(String reason) {
      error.setText(reason);
      field.pseudoClassStateChanged(ERROR, !reason.isEmpty());
   }

   private void changed(PanelModel source, Change change) {
      if (change == Change.LOCATION && !editing) rebuild();
   }

   private void rebuild() {
      root.getChildren().clear();
      chain.clear();
      crumbs.clear();
      showError("");
      Path location = panel.location();
      if (location == null) return;
      // Through the archives that the folder is in, out to the folder of this computer or server holding them.
      root.getChildren().add(icons.icon(panel.localFolder().isPresent() ? "drive" : "server", 16));
      for (Path p = location; p != null; p = p.getParent() == null ? container(p) : p.getParent()) {
         chain.addFirst(p);
      }
      for (int i = 0; i < chain.size(); i++) {
         Path path = chain.get(i);
         Button button = crumb(label(path), i == chain.size() - 1);
         boolean archive = path.getParent() == null && panel.source().container(path).isPresent();
         if (archive) button.setGraphic(icons.icon("file-archive", 14));
         button.setOnAction(e -> open(path));
         crumbs.add(segment(button, i > 0));
      }
      Button more = crumb("…", false);
      more.setOnAction(e -> open(hidden));
      ellipsis = segment(more, true);
      root.getChildren().addAll(crumbs);
      root.getChildren().add(2, ellipsis);
      root.getChildren().addAll(gap, end);
      fit();
   }

   private void open(Path path) {
      onUse.run();
      panel.navigate(path);
   }

   private void fit() {
      if (editing || root.getWidth() <= 0 || crumbs.isEmpty()) return;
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
      if (separated) segment.getChildren().addFirst(icons.icon("chevRight", 12));
      return segment;
   }

   private static Button crumb(String text, boolean current) {
      Button button = new Button(text);
      button.getStyleClass().add("crumb");
      if (current) button.getStyleClass().add("current");
      else button.setMinWidth(Region.USE_PREF_SIZE);
      button.setFocusTraversable(false);
      return button;
   }

   private static void show(Node node, boolean visible) {
      node.setVisible(visible);
      node.setManaged(visible);
   }

   /// The folder holding the archive whose root this is.
   private Path container(Path root) {
      return panel.source().container(root).map(Path::getParent).orElse(null);
   }

   private String label(Path path) {
      return path.getFileName() == null ? panel.source().rootName(path) : path.getFileName().toString();
   }
}
