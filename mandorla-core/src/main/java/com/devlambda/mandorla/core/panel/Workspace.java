package com.devlambda.mandorla.core.panel;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * The two panels and which one is active. The active panel is the source of operations and the inactive one their
 * target.
 */
public class Workspace {

   private final PanelState left;
   private final PanelState right;
   private final List<Consumer<Side>> activeListeners = new ArrayList<>();

   private Side activeSide = Side.LEFT;

   public Workspace(PanelState left, PanelState right) {
      this.left = left;
      this.right = right;
   }

   public PanelState left() {
      return left;
   }

   public PanelState right() {
      return right;
   }

   public Side activeSide() {
      return activeSide;
   }

   public PanelState active() {
      return panel(activeSide);
   }

   public PanelState inactive() {
      return panel(activeSide.opposite());
   }

   public PanelState panel(Side side) {
      return side == Side.LEFT ? left : right;
   }

   public void activate(Side side) {
      if (side != activeSide) {
         activeSide = side;
         activeListeners.forEach(listener -> listener.accept(side));
      }
   }

   public void switchActive() {
      activate(activeSide.opposite());
   }

   /** Notified with the newly active side. */
   public void addActiveListener(Consumer<Side> listener) {
      activeListeners.add(listener);
   }

   public enum Side {
      LEFT, RIGHT;

      public Side opposite() {
         return this == LEFT ? RIGHT : LEFT;
      }
   }
}
