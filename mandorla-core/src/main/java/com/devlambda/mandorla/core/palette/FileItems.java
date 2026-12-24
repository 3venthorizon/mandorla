package com.devlambda.mandorla.core.palette;

import com.devlambda.mandorla.core.fs.FileEntry;
import com.devlambda.mandorla.core.fs.FileKind;
import com.devlambda.mandorla.core.panel.PanelModel;
import com.devlambda.mandorla.core.panel.Workspace;

import java.util.List;

/// What the active panel shows. Choosing an entry puts the cursor on it.
public final class FileItems implements PaletteSource {

   private final Workspace workspace;

   public FileItems(Workspace workspace) {
      this.workspace = workspace;
   }

   @Override
   public List<PaletteItem> items() {
      PanelModel panel = workspace.active();
      return panel.entries().stream()
            .map(e -> item(panel, e))
            .toList();
   }

   private static PaletteItem item(PanelModel panel, FileEntry entry) {
      return new PaletteItem(entry.name(), FileKind.of(entry).icon(), "",
            () -> panel.setCursor(entry.path()));
   }
}
