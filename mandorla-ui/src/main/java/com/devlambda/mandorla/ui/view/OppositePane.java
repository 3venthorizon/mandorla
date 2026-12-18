package com.devlambda.mandorla.ui.view;

import com.devlambda.mandorla.core.panel.Side;
import com.devlambda.mandorla.core.panel.Workspace;
import javafx.scene.Node;
import javafx.scene.layout.StackPane;

import java.util.EnumMap;
import java.util.Map;

/// The layer over the list of the inactive panel, where something about the active panel's files is shown:
/// the preview or the properties, one at a time. It changes sides with the active panel.
final class OppositePane {

   private final Workspace workspace;
   private final Map<Side, StackPane> slots = new EnumMap<>(Side.class);
   private Sheet shown;

   OppositePane(Workspace workspace) {
      this.workspace = workspace;
      for (Side side : Side.values()) {
         StackPane slot = new StackPane();
         slot.setPickOnBounds(false);
         slot.setMinSize(0, 0);
         slots.put(side, slot);
      }
      workspace.onActiveChanged(s -> place());
   }

   /// The layer to put over the list of the panel on this side.
   Node slot(Side side) {
      return slots.get(side);
   }

   boolean contains(Node node) {
      return slots.containsValue(node);
   }

   /// Opens `sheet` in place of whatever is open, or closes it if it is open.
   void toggle(Sheet sheet) {
      Sheet before = shown;
      shown = before == sheet ? null : sheet;
      if (before != null) before.setOpen(false);
      if (shown != null) shown.setOpen(true);
      place();
   }

   private void place() {
      slots.values().forEach(s -> s.getChildren().clear());
      if (shown != null) {
         slots.get(workspace.activeSide().opposite()).getChildren().add(shown.node());
         shown.placed();
      }
   }

   interface Sheet {

      Node node();

      /// Called before the sheet is placed, and when it is closed.
      void setOpen(boolean open);

      /// Called once the sheet is on the inactive side, also after the sides changed.
      void placed();
   }
}
