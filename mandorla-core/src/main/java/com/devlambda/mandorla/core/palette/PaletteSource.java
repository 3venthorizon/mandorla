package com.devlambda.mandorla.core.palette;

import java.util.List;

/// Something the palette can search. Asked again for every search, so the answer may follow the app's state.
public interface PaletteSource {

   List<PaletteItem> items();

   /// What to offer before anything is typed.
   default List<PaletteItem> suggestions() {
      return List.of();
   }
}
