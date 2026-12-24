package com.devlambda.mandorla.core.panel;

import com.devlambda.mandorla.core.panel.PanelListener.Change;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/// Folders worth going back to: the user's favourites, and those shown recently in either panel. Only on this
/// computer, as those on a server cannot be opened without connecting first.
public final class Places {

   private static final int MOST_RECENT = 30;

   private final List<Runnable> listeners = new ArrayList<>();
   private final Map<PanelModel, Path> shown = new IdentityHashMap<>();
   private List<Path> favourites = List.of();
   private List<Path> recent = List.of();

   public Places(Workspace workspace) {
      for (Side side : Side.values()) {
         workspace.panel(side).addListener(this::panelChanged);
      }
   }

   /// `listener` runs when the favourites change.
   public void onFavouritesChanged(Runnable listener) {
      listeners.add(listener);
   }

   /// In the order in which they were added.
   public List<Path> favourites() {
      return favourites;
   }

   public void setFavourites(List<Path> folders) {
      favourites = folders.stream()
            .distinct()
            .toList();
      listeners.forEach(Runnable::run);
   }

   /// `folder` is null while a panel has none open.
   public boolean isFavourite(Path folder) {
      return folder != null && favourites.contains(folder);
   }

   public void toggleFavourite(Path folder) {
      List<Path> changed = new ArrayList<>(favourites);
      if (!changed.remove(folder)) changed.add(folder);
      setFavourites(changed);
   }

   /// The latest first.
   public List<Path> recent() {
      return recent;
   }

   public void setRecent(List<Path> folders) {
      recent = folders.stream()
            .distinct()
            .limit(MOST_RECENT)
            .toList();
   }

   /// Only arriving in a folder counts, not listing it again. One that cannot be opened is forgotten.
   private void panelChanged(PanelModel panel, Change change) {
      if (change != Change.LOCATION || panel.loading()) return;
      Path location = panel.location();
      boolean arrived = !location.equals(shown.put(panel, location));
      if (!panel.local()) return;
      List<Path> changed = new ArrayList<>(recent);
      if (panel.error().isPresent()) changed.remove(location);
      else if (arrived) changed.addFirst(location);
      setRecent(changed);
   }
}
