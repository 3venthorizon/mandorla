package com.devlambda.mandorla.core.panel;

import com.devlambda.mandorla.core.fs.FileEntry;
import com.devlambda.mandorla.core.fs.FileSource;
import com.devlambda.mandorla.core.fs.FileSource.Space;
import com.devlambda.mandorla.core.panel.PanelListener.Change;

import java.io.IOException;
import java.nio.file.FileSystem;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.time.Clock;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import java.util.function.Function;

/// One panel's state. Listing runs on `io`; results and all notifications are delivered on `ui`.
/// Every method other than the listener callbacks must be called on the `ui` thread.
public final class PanelModel {

   private final FileSource source;
   private final Executor io;
   private final Executor ui;
   private final Clock clock;
   private final List<PanelListener> listeners = new ArrayList<>();
   private final Deque<Path> back = new ArrayDeque<>();
   private final Deque<Path> forward = new ArrayDeque<>();
   private final Set<Path> marked = new HashSet<>();
   private final AtomicLong generation = new AtomicLong();

   /// While a range is being extended: where it started, and what was marked before.
   private int rangeStart;
   private Set<Path> markedBeforeRange;
   /// Set while `actOn` runs, in place of the marks and the cursor.
   private List<FileEntry> actingOn;

   private Path location;
   private List<FileEntry> all = List.of();
   private List<FileEntry> entries = List.of();
   private int cursor = -1;
   private Sort sort = Sort.DEFAULT;
   private Grouping grouping = Grouping.NONE;
   private List<Grouping.Run> groups = List.of();
   private boolean showHidden;
   private boolean loading;
   private String error;
   private Optional<Space> space = Optional.empty();
   private PanelFilter filter;
   private int unfiltered;

   public PanelModel(FileSource source, Executor io, Executor ui) {
      this(source, io, ui, Clock.systemDefaultZone());
   }

   /// `clock` tells which day it is, for the groups by date.
   public PanelModel(FileSource source, Executor io, Executor ui, Clock clock) {
      this.source = source;
      this.io = io;
      this.ui = ui;
      this.clock = clock;
   }

   public void addListener(PanelListener listener) {
      listeners.add(listener);
   }

   public void removeListener(PanelListener listener) {
      listeners.remove(listener);
   }

   public FileSource source() {
      return source;
   }

   public Path location() {
      return location;
   }

   public List<FileEntry> entries() {
      return entries;
   }

   /// Of the drive with the folder; that of the previous folder while loading.
   public Optional<Space> space() {
      return space;
   }

   /// Whether the folder is on another computer.
   public boolean remote() {
      return location != null && source.remote(location);
   }

   /// Including the hidden ones, even while they are not shown.
   public List<FileEntry> allEntries() {
      return all;
   }

   /// Whether the folder is on a file system with modes, owners and groups.
   public boolean hasUnixAttributes() {
      return all.stream().anyMatch(e -> e.unix().isPresent());
   }

   public int cursor() {
      return cursor;
   }

   public Optional<FileEntry> cursorEntry() {
      return cursor >= 0 && cursor < entries.size() ? Optional.of(entries.get(cursor)) : Optional.empty();
   }

   public Optional<PanelFilter> filter() {
      return Optional.ofNullable(filter);
   }

   /// How many entries would be shown without the filter.
   public int unfilteredCount() {
      return unfiltered;
   }

   /// Shows only what `next` lets through, until it is cleared or the panel leaves its folder. The cursor stays on
   /// its entry while that is shown.
   public void setFilter(PanelFilter next) {
      replaceFilter(next);
   }

   public void clearFilter() {
      if (filter != null) replaceFilter(null);
   }

   private void replaceFilter(PanelFilter next) {
      Path keep = cursorEntry().map(FileEntry::path).orElse(null);
      filter = next;
      fire(Change.FILTER);
      applyEntries(null);
      if (keep != null) setCursor(keep);
   }

   /// Opens the folder that holds `entry`, with the cursor on it.
   public void reveal(Path entry) {
      if (entry.getParent() != null) navigateTo(entry.getParent(), entry.getFileName().toString());
   }

   public Sort sort() {
      return sort;
   }

   public boolean showHidden() {
      return showHidden;
   }

   public boolean loading() {
      return loading;
   }

   public Optional<String> error() {
      return Optional.ofNullable(error);
   }

   public boolean canGoBack() {
      return !back.isEmpty();
   }

   public boolean canGoForward() {
      return !forward.isEmpty();
   }

   public void navigate(Path directory) {
      navigateTo(directory, null);
   }

   /// Opens what the user typed: a folder, absolute or relative to the one shown, or a file, whose folder opens with
   /// the cursor on it. Otherwise the panel stays where it is and `failed` gets the reason.
   public void goTo(String typed, Runnable opened, Consumer<String> failed) {
      Path target;
      try {
         target = resolve(typed);
      } catch (InvalidPathException _) {
         failed.accept("That is not a path");
         return;
      }
      io.execute(() -> find(target, opened, failed));
   }

   public void up() {
      if (location != null && location.getParent() != null) {
         navigateTo(location.getParent(), location.getFileName().toString());
      }
   }

   public void back() {
      if (!back.isEmpty()) {
         forward.push(location);
         go(back.pop(), null);
      }
   }

   public void forward() {
      if (!forward.isEmpty()) {
         back.push(location);
         go(forward.pop(), null);
      }
   }

   /// Forgets all folders of a file system that is going away. If it is shown, the latest other folder is opened,
   /// or else `home`.
   public void leave(FileSystem gone, Path home) {
      back.removeIf(p -> p.getFileSystem() == gone);
      forward.removeIf(p -> p.getFileSystem() == gone);
      if (location != null && location.getFileSystem() == gone) go(back.isEmpty() ? home : back.pop(), null);
   }

   public void refresh() {
      refresh(cursorEntry().map(FileEntry::name).orElse(null));
   }

   /// Lists the folder again and puts the cursor on the entry with this name, if there is one.
   public void refresh(String focusName) {
      if (location != null) load(location, focusName, false);
   }

   public void setCursor(int index) {
      markedBeforeRange = null;
      placeCursor(index);
   }

   /// Does nothing if the entry is no longer shown.
   public void setCursor(Path path) {
      entries.stream().filter(e -> e.path().equals(path)).findFirst().ifPresent(e -> setCursor(entries.indexOf(e)));
   }

   private void placeCursor(int index) {
      int clamped = entries.isEmpty() ? -1 : Math.clamp(index, 0, entries.size() - 1);
      if (clamped != cursor) {
         cursor = clamped;
         fire(Change.CURSOR);
      }
   }

   public void moveCursor(int delta) {
      setCursor(cursor + delta);
   }

   public boolean isMarked(FileEntry entry) {
      return marked.contains(entry.path());
   }

   public List<FileEntry> markedEntries() {
      return entries.stream().filter(this::isMarked).toList();
   }

   /// What a command acts on: the marked entries, or else the one under the cursor.
   public List<FileEntry> selection() {
      if (actingOn != null) return actingOn;
      List<FileEntry> selected = markedEntries();
      return selected.isEmpty() ? cursorEntry().stream().toList() : selected;
   }

   public long markedSize() {
      return markedEntries().stream().mapToLong(FileEntry::size).sum();
   }

   /// Marks or unmarks the entry under the cursor and moves down, as commanders do.
   public void toggleMark() {
      cursorEntry().ifPresent(this::toggleMarkAndAdvance);
   }

   public void toggleMark(int index) {
      setCursor(index);
      cursorEntry().ifPresent(this::flipMark);
   }

   /// Moves the cursor to `index` and marks everything from where the cursor was. Further calls move the end of the
   /// same range, so going back unmarks again, but never what was marked before.
   public void extendMarks(int index) {
      if (entries.isEmpty()) return;
      if (markedBeforeRange == null) {
         markedBeforeRange = Set.copyOf(marked);
         rangeStart = cursor;
      }
      placeCursor(index);
      marked.clear();
      marked.addAll(markedBeforeRange);
      entries.subList(Math.min(rangeStart, cursor), Math.max(rangeStart, cursor) + 1)
            .forEach(e -> marked.add(e.path()));
      fire(Change.MARKS);
   }

   /// Runs `action` with `entries` as the selection, such as files dragged from a row that is not marked, so that
   /// commands act on them while the marks stay. Commands read the selection when they start.
   public void actOn(List<FileEntry> entries, Runnable action) {
      List<FileEntry> before = actingOn;
      actingOn = List.copyOf(entries);
      try {
         action.run();
      } finally {
         actingOn = before;
      }
   }

   public void invertMarks() {
      if (entries.isEmpty()) return;
      markedBeforeRange = null;
      for (FileEntry entry : entries) {
         if (!marked.remove(entry.path())) marked.add(entry.path());
      }
      fire(Change.MARKS);
   }

   public void markAll() {
      markedBeforeRange = null;
      entries.forEach(e -> marked.add(e.path()));
      fire(Change.MARKS);
   }

   /// Replaces the marks. Entries that are not shown cannot be marked.
   public void setMarks(Collection<Path> paths) {
      markedBeforeRange = null;
      marked.clear();
      entries.stream().map(FileEntry::path).filter(Set.copyOf(paths)::contains).forEach(marked::add);
      fire(Change.MARKS);
   }

   public void unmark(Collection<Path> paths) {
      markedBeforeRange = null;
      if (marked.removeAll(Set.copyOf(paths))) fire(Change.MARKS);
   }

   public void clearMarks() {
      markedBeforeRange = null;
      if (!marked.isEmpty()) {
         marked.clear();
         fire(Change.MARKS);
      }
   }

   public void setSort(Sort next) {
      sort = next;
      String keep = cursorEntry().map(FileEntry::name).orElse(null);
      applyEntries(keep);
   }

   public Grouping grouping() {
      return grouping;
   }

   /// The groups of `entries`, one after the other; empty without grouping.
   public List<Grouping.Run> groups() {
      return groups;
   }

   public void setGrouping(Grouping next) {
      grouping = next;
      String keep = cursorEntry().map(FileEntry::name).orElse(null);
      applyEntries(keep);
   }

   public void setShowHidden(boolean show) {
      showHidden = show;
      String keep = cursorEntry().map(FileEntry::name).orElse(null);
      applyEntries(keep);
   }

   private void navigateTo(Path directory, String focusName) {
      if (location != null && !location.equals(directory)) {
         back.push(location);
         forward.clear();
      }
      go(directory, focusName);
   }

   private Path resolve(String typed) {
      String text = typed.strip();
      // As Windows copies paths.
      boolean quoted = text.length() > 1 && text.startsWith("\"") && text.endsWith("\"");
      if (quoted) text = text.substring(1, text.length() - 1);
      boolean home = "~".equals(text) || text.startsWith("~/") || text.startsWith("~\\");
      if (home && !remote()) text = System.getProperty("user.home") + text.substring(1);
      // `D:` alone is relative to the folder last used on that drive. Before the panel has a folder, as when the
      // app starts with one to open, this computer's.
      Path base = location == null ? Path.of("") : location;
      return base.resolve(text).toAbsolutePath().normalize();
   }

   private void find(Path target, Runnable opened, Consumer<String> failed) {
      Runnable result;
      try {
         if (Files.isDirectory(target)) {
            result = () -> show(target, null, opened);
         } else if (Files.exists(target) && target.getParent() != null) {
            result = () -> show(target.getParent(), target.getFileName().toString(), opened);
         } else {
            result = () -> failed.accept("There is no such folder");
         }
      } catch (RuntimeException e) {
         String reason = describe(e);
         result = () -> failed.accept(reason);
      }
      ui.execute(result);
   }

   private void show(Path folder, String focusName, Runnable opened) {
      navigateTo(folder, focusName);
      opened.run();
   }

   private void go(Path directory, String focusName) {
      boolean moved = !directory.equals(location);
      location = directory;
      if (moved) marked.clear();
      if (moved && filter != null) {
         filter = null;
         fire(Change.FILTER);
      }
      load(directory, focusName, moved);
   }

   private void load(Path directory, String focusName, boolean moved) {
      long ticket = generation.incrementAndGet();
      loading = true;
      error = null;
      fire(Change.LOCATION);
      io.execute(() -> list(ticket, directory, focusName, moved));
   }

   private void list(long ticket, Path directory, String focusName, boolean moved) {
      List<FileEntry> listed;
      String failure = null;
      try {
         listed = source.list(directory);
      } catch (NoSuchFileException e) {
         if (!moved && directory.getParent() != null) {
            ui.execute(() -> showParent(ticket, directory.getParent()));
            return;
         }
         listed = List.of();
         failure = describe(e);
      } catch (IOException | RuntimeException e) {
         // Also runtime exceptions, such as those of a listing that breaks off, or it would go on loading forever.
         listed = List.of();
         failure = describe(e);
      }
      Listing result = new Listing(listed, failure, failure == null ? source.space(directory) : Optional.empty());
      ui.execute(() -> applyLoad(ticket, result, focusName, moved));
   }

   /// The folder being shown was deleted or moved away: show the nearest parent that still exists.
   private void showParent(long ticket, Path parent) {
      if (ticket == generation.get()) {
         location = parent;
         marked.clear();
         load(parent, null, false);
      }
   }

   private void applyLoad(long ticket, Listing listing, String focusName, boolean moved) {
      if (ticket != generation.get()) return;
      loading = false;
      error = listing.failure();
      all = listing.entries();
      space = listing.space();
      if (moved) cursor = -1;
      Set<Path> present = new HashSet<>();
      all.forEach(e -> present.add(e.path()));
      marked.retainAll(present);
      fire(Change.LOCATION);
      applyEntries(focusName);
   }

   private void applyEntries(String focusName) {
      markedBeforeRange = null;
      List<FileEntry> base = filter == null ? all : filter.deep().orElse(all);
      List<FileEntry> visible = base.stream().filter(e -> showHidden || !e.hidden()).toList();
      unfiltered = visible.size();
      Function<FileEntry, Grouping.Group> grouper = grouping.grouper(clock);
      Comparator<FileEntry> order = Comparator.comparingInt((FileEntry e) -> grouper.apply(e).order())
            .thenComparing(sort.comparator());
      entries = (filter == null ? visible.stream() : visible.stream().filter(filter.matches()))
            .sorted(order).toList();
      groups = grouping == Grouping.NONE ? List.of() : runs(grouper);
      Set<Path> shown = new HashSet<>();
      entries.forEach(e -> shown.add(e.path()));
      marked.retainAll(shown);
      int focus = indexOf(focusName);
      if (focus >= 0) cursor = focus;
      else cursor = entries.isEmpty() ? -1 : Math.clamp(cursor, 0, entries.size() - 1);
      fire(Change.ENTRIES);
      fire(Change.CURSOR);
      fire(Change.MARKS);
   }

   private List<Grouping.Run> runs(Function<FileEntry, Grouping.Group> grouper) {
      List<Grouping.Run> runs = new ArrayList<>();
      int start = 0;
      for (int i = 1; i <= entries.size(); i++) {
         String label = grouper.apply(entries.get(start)).label();
         if (i == entries.size() || !grouper.apply(entries.get(i)).label().equals(label)) {
            runs.add(new Grouping.Run(label, start, i - start));
            start = i;
         }
      }
      return List.copyOf(runs);
   }

   private int indexOf(String name) {
      if (name == null) return -1;
      for (int i = 0; i < entries.size(); i++) {
         if (entries.get(i).name().equals(name)) return i;
      }
      return -1;
   }

   private void toggleMarkAndAdvance(FileEntry entry) {
      flipMark(entry);
      moveCursor(1);
   }

   private void flipMark(FileEntry entry) {
      if (!marked.remove(entry.path())) marked.add(entry.path());
      fire(Change.MARKS);
   }

   private void fire(Change change) {
      for (PanelListener listener : List.copyOf(listeners)) {
         listener.changed(this, change);
      }
   }

   private static String describe(Exception e) {
      String detail = e.getMessage();
      if (detail != null && e.getClass() == IOException.class) return detail;
      return e.getClass().getSimpleName() + (detail == null ? "" : ": " + detail);
   }

   private record Listing(List<FileEntry> entries, String failure, Optional<Space> space) {
   }
}
