package com.devlambda.mandorla.ui.view;

import com.devlambda.mandorla.core.panel.PanelModel;
import com.devlambda.mandorla.core.panel.Side;
import com.devlambda.mandorla.core.tools.PathCommands;
import com.devlambda.mandorla.ui.SystemClipboard;
import com.devlambda.mandorla.ui.View;
import com.devlambda.mandorla.ui.icon.IconSet;
import javafx.animation.PauseTransition;
import javafx.css.PseudoClass;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Tooltip;
import javafx.util.Duration;

/// Copies the panel's folder. For a moment after anything is copied from this panel it shows a check, and stays
/// visible meanwhile; otherwise the stylesheet shows it only while the pointer is on the path.
public final class CopyPathButton implements View {

   private static final PseudoClass COPIED = PseudoClass.getPseudoClass("copied");

   private final IconSet icons;
   private final Button button = new Button();
   private final PauseTransition shown = new PauseTransition(Duration.seconds(1.5));

   public CopyPathButton(Side side, PanelModel panel, SystemClipboard clipboard, IconSet icons, String hint) {
      this.icons = icons;
      button.getStyleClass().add("copy-path");
      button.setFocusTraversable(false);
      Tooltip tooltip = new Tooltip(hint);
      tooltip.setShowDelay(Duration.millis(300));
      button.setTooltip(tooltip);
      button.setOnAction(e -> PathCommands.copyFolder(side, panel, clipboard));
      clipboard.onCopied(side, this::copied);
      shown.setOnFinished(e -> show(false));
      show(false);
   }

   @Override
   public Node node() {
      return button;
   }

   private void copied() {
      show(true);
      shown.playFromStart();
   }

   private void show(boolean copied) {
      button.setGraphic(icons.icon(copied ? "check" : "copy", 16));
      button.pseudoClassStateChanged(COPIED, copied);
   }
}
