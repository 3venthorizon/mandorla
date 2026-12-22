package com.devlambda.mandorla.core.panel;

@FunctionalInterface
public interface PanelListener {

   void changed(PanelModel panel, Change change);

   enum Change {
      /// The location, loading state or error changed.
      LOCATION,
      ENTRIES,
      CURSOR,
      MARKS,
      /// The filter was set or cleared. `ENTRIES` follows.
      FILTER
   }
}
