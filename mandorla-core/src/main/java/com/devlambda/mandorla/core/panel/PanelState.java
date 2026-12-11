package com.devlambda.mandorla.core.panel;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicBoolean;

import com.devlambda.mandorla.core.fs.DirectoryService;
import com.devlambda.mandorla.core.fs.EntryOrder;
import com.devlambda.mandorla.core.fs.FsEntry;
import com.devlambda.mandorla.core.fs.SortKey;

/**
 * Toolkit-free model of one file panel: location, visible entries, sort, hidden-file filter, cursor and navigation
 * history.
 *
 * <p>All methods must be called on the callback thread, which is also the thread {@link PanelListener}s run on (the
 * UI thread in the application). Directories are read on the load executor and the results are posted back through
 * the callback executor. A new navigation cancels the one still loading; the location, and the history, only change
 * once the first batch of the new directory has arrived, so a failed navigation leaves the panel untouched.
 *
 * <p>While a directory loads, only its first batch is published; the complete, sorted listing follows when the
 * load finishes.
 */
public class PanelState {

   private final DirectoryService directoryService;
   private final Executor loadExecutor;
   private final Executor callbackExecutor;
   private final NavigationHistory history = new NavigationHistory();
   private final List<PanelListener> listeners = new CopyOnWriteArrayList<>();

   private Path location;
   private List<FsEntry> loaded = new ArrayList<>();
   private List<FsEntry> entries = List.of();
   private SortKey sortKey = SortKey.NAME;
   private boolean ascending = true;
   private boolean showHidden;
   private boolean loading;
   private IOException loadError;
   private Path cursor;
   private Load currentLoad;

   public PanelState(DirectoryService directoryService, Executor loadExecutor, Executor callbackExecutor) {
      this.directoryService = directoryService;
      this.loadExecutor = loadExecutor;
      this.callbackExecutor = callbackExecutor;
   }

   public void addListener(PanelListener listener) {
      listeners.add(listener);
   }

   public void removeListener(PanelListener listener) {
      listeners.remove(listener);
   }

   public Optional<Path> location() {
      return Optional.ofNullable(location);
   }

   /** Visible entries (hidden ones filtered out unless shown), in the current sort order. */
   public List<FsEntry> entries() {
      return entries;
   }

   public Optional<Path> cursor() {
      return Optional.ofNullable(cursor);
   }

   public Optional<FsEntry> cursorEntry() {
      return entries.stream().filter(entry -> entry.path().equals(cursor)).findFirst();
   }

   public SortKey sortKey() {
      return sortKey;
   }

   public boolean ascending() {
      return ascending;
   }

   public boolean showHidden() {
      return showHidden;
   }

   public boolean loading() {
      return loading;
   }

   /** The failure of the most recent navigation, if it failed. */
   public Optional<IOException> loadError() {
      return Optional.ofNullable(loadError);
   }

   public boolean canGoBack() {
      return history.peekBack().isPresent();
   }

   public boolean canGoForward() {
      return history.peekForward().isPresent();
   }

   public boolean canGoUp() {
      return location != null && location.getParent() != null;
   }

   public void navigate(Path target) {
      start(target, null, Mode.PUSH);
   }

   /** Goes to the parent folder and puts the cursor on the folder just left. */
   public void goUp() {
      if (canGoUp()) {
         start(location.getParent(), location, Mode.PUSH);
      }
   }

   public void back() {
      history.peekBack().ifPresent(target -> start(target, location, Mode.BACK));
   }

   public void forward() {
      history.peekForward().ifPresent(target -> start(target, null, Mode.FORWARD));
   }

   /** Reloads the current folder, keeping the cursor where possible. */
   public void refresh() {
      if (location != null) {
         start(location, cursor, Mode.PUSH);
      }
   }

   public void setCursor(Path path) {
      if (!Objects.equals(cursor, path)) {
         cursor = path;
         fire(PanelChange.CURSOR);
      }
   }

   public void setSort(SortKey key, boolean ascending) {
      if (key == sortKey && ascending == this.ascending) {
         return;
      }

      this.sortKey = key;
      this.ascending = ascending;
      fire(PanelChange.SORT);
      rebuild(null);
   }

   /** Sorts by {@code key}; choosing the key that is already active reverses the direction. */
   public void toggleSort(SortKey key) {
      setSort(key, key != sortKey || !ascending);
   }

   public void setShowHidden(boolean showHidden) {
      if (this.showHidden != showHidden) {
         this.showHidden = showHidden;
         fire(PanelChange.FILTER);
         rebuild(null);
      }
   }

   private void start(Path target, Path hint, Mode mode) {
      if (currentLoad != null) {
         currentLoad.cancelled.set(true);
      }

      Load load = new Load(target, hint, mode);
      currentLoad = load;
      loading = true;
      loadError = null;
      fire(PanelChange.LOADING);
      loadExecutor.execute(() -> read(load));
   }

   /** Runs on the load executor. */
   private void read(Load load) {
      try {
         directoryService.list(load.target, DirectoryService.DEFAULT_BATCH_SIZE,
               batch -> callbackExecutor.execute(() -> accept(load, batch)), load.cancelled::get);
         callbackExecutor.execute(() -> complete(load));
      } catch (IOException e) {
         callbackExecutor.execute(() -> fail(load, e));
      }
   }

   private void accept(Load load, List<FsEntry> batch) {
      if (load != currentLoad) {
         return;
      }

      load.collected.addAll(batch);

      if (!load.committed) {
         commit(load);
         rebuild(load.hint);
      }
   }

   private void complete(Load load) {
      if (load != currentLoad) {
         return;
      }

      if (!load.committed) {
         commit(load);
      }

      loading = false;
      rebuild(load.hint);
      fire(PanelChange.LOADING);
   }

   private void fail(Load load, IOException error) {
      if (load != currentLoad) {
         return;
      }

      loading = false;
      loadError = error;
      fire(PanelChange.ERROR);
      fire(PanelChange.LOADING);
   }

   private void commit(Load load) {
      Path previous = location;

      switch (load.mode) {
         case PUSH -> recordVisit(previous, load.target);
         case BACK -> history.moveBack(previous);
         case FORWARD -> history.moveForward(previous);
      }

      location = load.target;
      loaded = load.collected;
      load.committed = true;
      fire(PanelChange.LOCATION);
   }

   private void recordVisit(Path previous, Path target) {
      if (previous != null && !previous.equals(target)) {
         history.visit(previous);
      }
   }

   private void rebuild(Path preferred) {
      Comparator<FsEntry> order = EntryOrder.of(sortKey, ascending);
      entries = loaded.stream().filter(this::isVisible).sorted(order).toList();
      fire(PanelChange.ENTRIES);

      Path next = resolveCursor(preferred, cursor);

      if (!Objects.equals(next, cursor)) {
         cursor = next;
         fire(PanelChange.CURSOR);
      }
   }

   private boolean isVisible(FsEntry entry) {
      return showHidden || !entry.hidden();
   }

   /** First candidate that is among the visible entries, else the first entry, else nothing. */
   private Path resolveCursor(Path... candidates) {
      for (Path candidate : candidates) {
         if (candidate != null && entries.stream().anyMatch(entry -> entry.path().equals(candidate))) {
            return candidate;
         }
      }

      return entries.isEmpty() ? null : entries.get(0).path();
   }

   private void fire(PanelChange change) {
      for (PanelListener listener : listeners) {
         listener.changed(this, change);
      }
   }

   private enum Mode {
      PUSH, BACK, FORWARD
   }

   private static final class Load {

      private final Path target;
      private final Path hint;
      private final Mode mode;
      private final AtomicBoolean cancelled = new AtomicBoolean();
      private final List<FsEntry> collected = new ArrayList<>();
      private boolean committed;

      private Load(Path target, Path hint, Mode mode) {
         this.target = target;
         this.hint = hint;
         this.mode = mode;
      }
   }
}
