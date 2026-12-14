package com.devlambda.mandorla.core.panel;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/// The two panels and which one is active. The inactive panel is the target of copy and move.
public final class Workspace {

   private final PanelModel left;
   private final PanelModel right;
   private final List<Consumer<Side>> activeListeners = new ArrayList<>();
   private Side active = Side.LEFT;

   public Workspace(PanelModel left, PanelModel right) {
      this.left = left;
      this.right = right;
   }

   public PanelModel panel(Side side) {
      return side == Side.LEFT ? left : right;
   }

   public Side activeSide() {
      return active;
   }

   public PanelModel active() {
      return panel(active);
   }

   public PanelModel inactive() {
      return panel(active.opposite());
   }

   public void onActiveChanged(Consumer<Side> listener) {
      activeListeners.add(listener);
   }

   public void activate(Side side) {
      if (side != active) {
         active = side;
         activeListeners.forEach(l -> l.accept(side));
      }
   }

   public void switchActive() {
      activate(active.opposite());
   }

   public void swapLocations() {
      var leftLocation = left.location();
      var rightLocation = right.location();
      if (leftLocation != null && rightLocation != null) {
         left.navigate(rightLocation);
         right.navigate(leftLocation);
      }
   }

   /// Shows the active panel's folder in the inactive panel too.
   public void mirror() {
      if (active().location() != null) {
         inactive().navigate(active().location());
      }
   }
}
