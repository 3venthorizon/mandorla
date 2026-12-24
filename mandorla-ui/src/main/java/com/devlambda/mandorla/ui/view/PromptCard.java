package com.devlambda.mandorla.ui.view;

import com.devlambda.mandorla.ui.View;
import com.devlambda.mandorla.ui.icon.IconSet;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.Label;
import javafx.scene.control.ToggleButton;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/// A question with its options, each reachable by one key.
final class PromptCard implements View {

   private static final String STYLE_CLASS = "prompt-card";

   private final IconSet icons;
   private final VBox root = new VBox();
   private final VBox content = new VBox();
   private final FlowPane options = new FlowPane();
   private final Map<KeyCode, ButtonBase> keys = new EnumMap<>(KeyCode.class);
   private ToggleButton toggle;
   private Node focusTarget = root;

   PromptCard(IconSet icons, String icon, String title) {
      this.icons = icons;
      Label heading = new Label(title);
      heading.getStyleClass().add("prompt-title");
      HBox header = new HBox(icons.icon(icon, 18), heading);
      header.getStyleClass().add("prompt-header");
      content.getStyleClass().add("prompt-content");
      options.getStyleClass().add("prompt-options");
      root.getStyleClass().add(STYLE_CLASS);
      root.setMaxHeight(Region.USE_PREF_SIZE);
      root.setFocusTraversable(true);
      KeyRouter.keepKeys(root);
      root.getChildren().addAll(header, content, options);
      root.addEventFilter(KeyEvent.KEY_PRESSED, this::pressed);
      root.addEventHandler(MouseEvent.MOUSE_PRESSED, e -> focusUnlessInside());
   }

   /// Whether `target` is a control inside a card, so that its keys belong to the card.
   static boolean contains(Object target) {
      for (Node n = target instanceof Node node ? node : null; n != null; n = n.getParent()) {
         if (n.getStyleClass().contains(STYLE_CLASS)) return true;
      }
      return false;
   }

   @Override
   public Node node() {
      return root;
   }

   boolean holds(Node node) {
      for (Node n = node; n != null; n = n.getParent()) {
         if (n == root) return true;
      }
      return false;
   }

   void add(Node... nodes) {
      content.getChildren().addAll(nodes);
   }

   Button option(String icon, String label, KeyCode key, Runnable action) {
      Button button = new Button(label, icons.icon(icon, 16));
      button.setOnAction(e -> action.run());
      place(button, key);
      return button;
   }

   void toggle(String label, KeyCode key) {
      toggle = new ToggleButton(label, icons.icon("check", 16));
      place(toggle, key);
   }

   boolean toggled() {
      return toggle != null && toggle.isSelected();
   }

   /// By default the card itself has the focus rather than a button, so that a key meant for the file list
   /// (Enter, Space) cannot answer a question that just appeared.
   void setFocusTarget(Node target) {
      focusTarget = target;
   }

   /// A click on one of several fields has already moved the keyboard there.
   private void focusUnlessInside() {
      if (!holds(root.getScene().getFocusOwner())) focus();
   }

   void focus() {
      focusTarget.requestFocus();
   }

   private void place(ButtonBase button, KeyCode key) {
      button.getStyleClass().add("prompt-option");
      button.setFocusTraversable(false);
      if (key.isLetterKey()) {
         Label hint = new Label(key.getName());
         hint.getStyleClass().add("key-hint");
         button.setGraphic(new HBox(6, button.getGraphic(), hint));
      }
      keys.put(key, button);
      options.getChildren().add(button);
   }

   /// Goes round the controls of the card, unless there are too few to choose from.
   private boolean moveFocus(boolean back) {
      List<Node> controls = new ArrayList<>();
      collectControls(content, controls);
      if (controls.size() < 2) return false;
      int now = controls.indexOf(root.getScene().getFocusOwner());
      int step = back ? -1 : 1;
      int next = now < 0 ? 0 : Math.floorMod(now + step, controls.size());
      controls.get(next).requestFocus();
      return true;
   }

   private static void collectControls(Node node, List<Node> controls) {
      if (!node.isVisible() || node.isDisabled()) return;
      if (node.isFocusTraversable()) {
         controls.add(node);
      } else if (node instanceof Parent parent) {
         parent.getChildrenUnmodifiable().forEach(child -> collectControls(child, controls));
      }
   }

   private void pressed(KeyEvent event) {
      if (event.getCode() == KeyCode.TAB && moveFocus(event.isShiftDown())) {
         event.consume();
         return;
      }
      ButtonBase button = keys.get(event.getCode());
      if (button != null && !event.isShortcutDown() && !event.isAltDown()) {
         event.consume();
         button.fire();
      }
   }
}
