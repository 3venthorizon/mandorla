package com.devlambda.mandorla.ui.view;

import javafx.event.EventTarget;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;

/// A card that opens below its button at the top of the window. It is in a layer of its own, to be put over the whole
/// window, so that opening it moves nothing. It closes when the user goes on elsewhere.
final class Popover {

   private static final double MARGIN = 12;
   private static final double GAP = 2;

   private final Region card;
   private final Node opener;
   private final boolean right;
   private final Runnable onOpen;
   private final Layer layer = new Layer();
   private Runnable returnFocus = () -> { };

   /// `right`: at the right edge of the window rather than the left one.
   Popover(Region card, Node opener, boolean right, Runnable onOpen) {
      this.card = card;
      this.opener = opener;
      this.right = right;
      this.onOpen = onOpen;
      card.setFocusTraversable(true);
      KeyRouter.keepKeys(card);
      layer.getChildren().add(card);
      layer.setVisible(false);
      layer.sceneProperty().addListener((o, was, now) -> watchFocus(now));
   }

   Node layer() {
      return layer;
   }

   void setReturnFocus(Runnable returnFocus) {
      this.returnFocus = returnFocus;
   }

   boolean isOpen() {
      return layer.isVisible();
   }

   void toggle() {
      if (isOpen()) {
         close();
      } else {
         layer.setVisible(true);
         onOpen.run();
         card.requestFocus();
      }
   }

   void close() {
      layer.setVisible(false);
      returnFocus.run();
   }

   /// To be told of every press in the window: one outside the card closes it, and still does what it does.
   void pressedAnywhere(MouseEvent event) {
      if (isOpen() && !within(event.getTarget(), card) && !within(event.getTarget(), opener)) close();
   }

   private void watchFocus(Scene scene) {
      if (scene != null) scene.focusOwnerProperty().addListener((o, was, now) -> focusMoved(now));
   }

   /// Focus that moved elsewhere in the window, to a question for instance, closes the card.
   private void focusMoved(Node owner) {
      if (owner != null && isOpen() && !within(owner, card)) layer.setVisible(false);
   }

   private static boolean within(EventTarget target, Node parent) {
      for (Node n = target instanceof Node node ? node : null; n != null; n = n.getParent()) {
         if (n == parent) return true;
      }
      return false;
   }

   private final class Layer extends Pane {

      Layer() {
         setPickOnBounds(false);
         setMinSize(0, 0);
      }

      @Override
      protected void layoutChildren() {
         double width = card.prefWidth(-1);
         double x = right ? getWidth() - width - MARGIN : MARGIN;
         card.resizeRelocate(x, TopBar.HEIGHT + GAP, width, card.prefHeight(width));
      }
   }
}
