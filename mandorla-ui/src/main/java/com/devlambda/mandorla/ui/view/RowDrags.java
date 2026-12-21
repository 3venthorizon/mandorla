package com.devlambda.mandorla.ui.view;

import com.devlambda.mandorla.core.fs.FileEntry;
import com.devlambda.mandorla.core.panel.Side;
import javafx.scene.input.MouseEvent;

/// What a panel tells about a press on one of its rows that may become a drag.
interface RowDrags {

   void pressed(Side side, FileEntry entry, MouseEvent event);

   void dragged(MouseEvent event);

   /// Whether the press had become a drag, which then ends.
   boolean released(MouseEvent event);
}
