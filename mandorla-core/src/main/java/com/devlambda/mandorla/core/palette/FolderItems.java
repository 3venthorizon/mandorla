package com.devlambda.mandorla.core.palette;

import com.devlambda.mandorla.core.panel.Places;
import com.devlambda.mandorla.core.panel.Workspace;

import java.nio.file.Path;
import java.util.List;
import java.util.function.Predicate;
import java.util.function.Supplier;

/// Folders from anywhere. Choosing one opens it in the active panel, so the one already open there is left out.
public final class FolderItems implements PaletteSource {

   private final Workspace workspace;
   private final String icon;
   private final boolean suggested;
   private final Supplier<List<Path>> folders;
   private final Predicate<Path> wanted;

   private FolderItems(Workspace workspace, String icon, boolean suggested, Supplier<List<Path>> folders,
         Predicate<Path> wanted) {
      this.workspace = workspace;
      this.icon = icon;
      this.suggested = suggested;
      this.folders = folders;
      this.wanted = wanted;
   }

   /// Also offered before anything is typed.
   public static FolderItems favourites(Places places, Workspace workspace) {
      return new FolderItems(workspace, "star", true, places::favourites, f -> true);
   }

   public static FolderItems recent(Places places, Workspace workspace) {
      return new FolderItems(workspace, "clock", false, places::recent, f -> !places.isFavourite(f));
   }

   @Override
   public List<PaletteItem> items() {
      return folders.get().stream()
            .filter(f -> wanted.test(f) && !f.equals(workspace.active().location()))
            .map(this::item)
            .toList();
   }

   @Override
   public List<PaletteItem> suggestions() {
      return suggested ? items() : List.of();
   }

   private PaletteItem item(Path folder) {
      Path name = folder.getFileName() == null ? folder : folder.getFileName();
      String parent = folder.getParent() == null ? "" : folder.getParent().toString();
      return new PaletteItem(name.toString(), icon, parent, () -> workspace.active().navigate(folder));
   }
}
