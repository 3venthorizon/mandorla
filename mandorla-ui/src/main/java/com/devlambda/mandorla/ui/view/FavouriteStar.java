package com.devlambda.mandorla.ui.view;

import com.devlambda.mandorla.core.panel.PanelListener.Change;
import com.devlambda.mandorla.core.panel.PanelModel;
import com.devlambda.mandorla.core.panel.Places;
import com.devlambda.mandorla.ui.View;
import com.devlambda.mandorla.ui.icon.IconSet;
import javafx.css.PseudoClass;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Tooltip;
import javafx.util.Duration;

/// Shows whether the panel's folder is a favourite, and changes that when clicked.
public final class FavouriteStar implements View {

   private static final PseudoClass FAVOURITE = PseudoClass.getPseudoClass("favourite");

   private final PanelModel panel;
   private final Places places;
   private final Button button = new Button();

   /// `hint` is the tooltip.
   public FavouriteStar(PanelModel panel, Places places, IconSet icons, String hint) {
      this.panel = panel;
      this.places = places;
      button.getStyleClass().add("favourite-star");
      button.setGraphic(icons.icon("star", 16));
      button.setFocusTraversable(false);
      Tooltip tooltip = new Tooltip(hint);
      tooltip.setShowDelay(Duration.millis(300));
      button.setTooltip(tooltip);
      button.setOnAction(e -> toggle());
      panel.addListener(this::panelChanged);
      places.onFavouritesChanged(this::update);
      update();
   }

   @Override
   public Node node() {
      return button;
   }

   private void toggle() {
      if (panel.location() != null) places.toggleFavourite(panel.location());
   }

   private void panelChanged(PanelModel source, Change change) {
      if (change == Change.LOCATION) update();
   }

   private void update() {
      button.setVisible(panel.location() == null || panel.local());
      button.pseudoClassStateChanged(FAVOURITE, places.isFavourite(panel.location()));
   }
}
