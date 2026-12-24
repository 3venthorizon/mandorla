package com.devlambda.mandorla.core.stats;

import com.devlambda.mandorla.core.fs.FileEntry;
import com.devlambda.mandorla.core.panel.PanelFilter;
import com.devlambda.mandorla.core.panel.PanelListener.Change;
import com.devlambda.mandorla.core.panel.PanelModel;
import com.devlambda.mandorla.core.stats.Counted.Base;
import com.devlambda.mandorla.core.stats.Counted.Choices;
import com.devlambda.mandorla.core.stats.Survey.Progress;

import java.nio.file.Path;
import java.time.Clock;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.regex.Pattern;

/// The statistics of one panel's folder, and the filter chosen in them, which the panel shows. Each dimension counts
/// the entries that the boxes and all *other* dimensions let through, as crossfilter does, so that a brushed one shows
/// what widening its brush would add. The folder picked in the icicle is one more such dimension.
///
/// Counting many entries takes long, so it runs on `io`, one calculation at a time: what is asked for meanwhile is
/// merged into the next. Until a calculation is done, the counts are those of the one before, while the picks and
/// boxes are always the latest.
///
/// All methods must be called on the `ui` thread.
public final class Statistics {

   /// The dimensions in the order they are shown at first.
   public static final List<String> ORDER = List.of("size", "type", "modified", "created", "accessed", "depth");

   /// Up to this many entries are counted at once, faster than the screen is drawn.
   private static final int FEW = 2_000;
   /// While a walk goes on, the charts rest between calculations for at least this long, and for `REST` times as
   /// long as the last one took.
   private static final long REST_NANOS = 500_000_000L;
   private static final int REST = 3;

   private final PanelModel panel;
   private final Executor io;
   private final Executor ui;
   private final Clock clock;
   private final List<Runnable> listeners = new ArrayList<>();

   private Path location;
   private boolean hidden;
   private boolean shown;
   private boolean deep;
   private long generation;
   private Survey survey;
   private Progress progress;
   private List<FileEntry> surveyed = List.of();
   private List<FileEntry> growing;
   /// Set while a folder opened from the statistics loads: it keeps the choices and takes in all below it.
   private boolean carrying;
   /// Whether the walk is the first of the folder, whose charts fill in as it goes. Later walks keep what the
   /// last one found until they are done.
   private boolean filling;

   private String name = "";
   private String extensions = "";
   private final Map<String, Set<Integer>> picks = new HashMap<>();
   private final Set<Path> folders = new LinkedHashSet<>();
   private boolean bySize = true;
   private List<String> order = ORDER;

   private Base base = Base.EMPTY;
   private Map<String, int[]> counts = Map.of();
   private int kept;
   private Icicle icicle;

   /// Raised when a calculation under way is of no use any more.
   private long epoch;
   private boolean calculating;
   /// Whether the calculation under way takes in the entries again.
   private boolean calculatingBase;
   private boolean wanted;
   private boolean wantedBase;
   private boolean wantedPush;
   private boolean calculated;
   private long finishedAt;
   private long took;

   public Statistics(PanelModel panel, Executor io, Executor ui, Clock clock) {
      this.panel = panel;
      this.io = io;
      this.ui = ui;
      this.clock = clock;
      location = panel.location();
      hidden = panel.showHidden();
      panel.addListener((p, change) -> changed(change));
   }

   public void addListener(Runnable listener) {
      listeners.add(listener);
   }

   public PanelModel panel() {
      return panel;
   }

   /// While shown, the statistics follow the folder; otherwise only while they filter it.
   public void setShown(boolean next) {
      if (next == shown) return;
      shown = next;
      if (shown) rebuild(false);
   }

   public boolean deep() {
      return deep;
   }

   /// Whether the statistics take in everything below the folder, rather than the folder's own entries only.
   public void setDeep(boolean next) {
      if (next == deep || location == null) return;
      deep = next;
      if (deep) {
         drop();
         resurvey();
         return;
      }
      cancelSurvey();
      drop();
      surveyed = List.of();
      progress = null;
      icicle = null;
      folders.clear();
      picks.remove("depth");
      rebuild(true);
   }

   /// Of the walk below the folder, while subfolders are taken in.
   public Optional<Progress> progress() {
      return deep ? Optional.ofNullable(progress) : Optional.empty();
   }

   public boolean surveying() {
      return survey != null;
   }

   /// Whether entries are still being taken in: by the walk, or by the calculation after it.
   public boolean counting() {
      return survey != null || calculating && calculatingBase;
   }

   /// Stops the walk and keeps what it found.
   public void stop() {
      if (survey == null) return;
      cancelSurvey();
      surveyed = List.copyOf(growing);
      growing = null;
      progress = new Progress(progress == null ? 0 : progress.count(), progress == null ? 0 : progress.unreadable(),
            true, false);
      rebuild(true);
   }

   public String name() {
      return name;
   }

   /// Names that hold `text`, in any case; with `*` or `?`, names that match it as a whole.
   public void setName(String text) {
      if (text.equals(name)) return;
      name = text;
      recount(true);
   }

   public String extensions() {
      return extensions;
   }

   /// Files with any of these extensions, apart by spaces or commas, with or without their dot.
   public void setExtensions(String text) {
      if (text.equals(extensions)) return;
      extensions = text;
      recount(true);
   }

   /// In the order they are shown.
   public List<Dimension> dimensions() {
      return base.dimensions();
   }

   public List<String> order() {
      return order;
   }

   /// Ids that are not in `ids` keep their place after them.
   public void setOrder(List<String> ids) {
      List<String> next = new ArrayList<>(
            ids.stream()
                  .filter(ORDER::contains)
                  .distinct()
                  .toList());
      ORDER.stream()
            .filter(id -> !next.contains(id))
            .forEach(next::add);
      if (next.equals(order)) return;
      order = List.copyOf(next);
      base = base.ordered(order);
      fire();
   }

   /// Per column, the entries that the boxes and the other dimensions let through.
   public int[] counts(Dimension dimension) {
      return counts.getOrDefault(dimension.id(), new int[dimension.columns()]);
   }

   public Set<Integer> picks(Dimension dimension) {
      return picks.getOrDefault(dimension.id(), Set.of());
   }

   /// Columns of one dimension that entries must lie in. Several columns are alternatives.
   public void setPicks(Dimension dimension, Set<Integer> columns) {
      setPicks(dimension, columns, true);
   }

   /// `filter` false only counts again, leaving the panel as it is, such as while a brush is being dragged.
   public void setPicks(Dimension dimension, Set<Integer> columns, boolean filter) {
      if (columns.isEmpty()) picks.remove(dimension.id());
      else picks.put(dimension.id(), Set.copyOf(columns));
      recount(filter);
   }

   /// The folders picked in the icicle: entries must lie below one of them.
   public Set<Path> folders() {
      return Collections.unmodifiableSet(folders);
   }

   /// Folders that are not below the panel's folder are left out, such as those of an icicle still shown while the
   /// panel has moved on.
   public void setFolders(Set<Path> picked) {
      Set<Path> next = new LinkedHashSet<>(picked);
      next.removeIf(f -> location == null || f.equals(location) || !f.startsWith(location));
      if (next.equals(folders)) return;
      folders.clear();
      folders.addAll(next);
      recount(true);
   }

   /// Opens `folder` in the panel and counts again all below it, keeping the boxes and the picks of the charts.
   /// The folders picked are dropped.
   public void open(Path folder) {
      if (location == null || folder.equals(location)) return;
      carrying = true;
      panel.navigate(folder);
   }

   /// Opens the folder above in the same way, with the panel's cursor on the folder it came from.
   public void openParent() {
      if (location == null || location.getParent() == null) return;
      carrying = true;
      panel.up();
   }

   public boolean bySize() {
      return bySize;
   }

   /// Whether the icicle sizes folders by bytes rather than by the number of entries.
   public void setBySize(boolean next) {
      if (next == bySize) return;
      bySize = next;
      recount(false);
   }

   /// Of the folders below the panel's folder, while subfolders are taken in and once some are counted. It stays the
   /// same object until the next calculation is done.
   public Optional<Icicle> icicle() {
      return deep ? Optional.ofNullable(icicle) : Optional.empty();
   }

   /// What the statistics count, before any filter.
   public int total() {
      return base.entries().size();
   }

   public long totalBytes() {
      return base.bytes();
   }

   /// What passes the boxes, the dimensions and the folders.
   public int kept() {
      return kept;
   }

   /// Whether the statistics filter the panel.
   public boolean active() {
      return deep || !picks.isEmpty() || !folders.isEmpty() || !name.isBlank() || !extensions.isBlank();
   }

   /// Empties the boxes and every pick, and takes in the folder's own entries only.
   public void clear() {
      name = "";
      extensions = "";
      picks.clear();
      folders.clear();
      if (deep) {
         setDeep(false);
         return;
      }
      recount(true);
   }

   /// `"lisbon" · .jpg .png · modified 2 days – 3 weeks ago`.
   public String describe() {
      return choices().describe(base.dimensions(), location, deep);
   }

   private void changed(Change change) {
      if (change == Change.LOCATION && !panel.loading()) loaded();
      if (change == Change.CURSOR) fire();
      if (change == Change.ENTRIES && panel.showHidden() != hidden) {
         hidden = panel.showHidden();
         if (deep) resurvey();
         else rebuild(true);
      }
   }

   private void loaded() {
      Path now = panel.location();
      if (!now.equals(location)) {
         // The panel dropped the filter when it left the folder.
         location = now;
         cancelSurvey();
         drop();
         surveyed = List.of();
         progress = null;
         folders.clear();
         if (carrying) {
            carrying = false;
            // The charts keep what they show until the first of the new folder is counted.
            base = base.emptied();
            deep = true;
            resurvey();
            return;
         }
         deep = false;
         icicle = null;
         name = "";
         extensions = "";
         picks.clear();
         folders.clear();
         rebuild(false);
         return;
      }
      if (deep) resurvey();
      else rebuild(true);
   }

   private void resurvey() {
      cancelSurvey();
      long ticket = ++generation;
      growing = new ArrayList<>();
      filling = surveyed.isEmpty();
      progress = new Progress(0, 0, false, false);
      Survey started = Survey.start(panel.source(), location, hidden, io, ui, (batch, p) -> found(ticket, batch, p));
      // Where `io` runs at once, the walk is over already.
      if (ticket == generation && !progress.done()) survey = started;
      fire();
   }

   private void cancelSurvey() {
      generation++;
      if (survey != null) survey.cancel();
      survey = null;
   }

   private void found(long ticket, List<FileEntry> batch, Progress next) {
      if (ticket != generation) return;
      growing.addAll(batch);
      progress = next;
      if (next.done()) {
         survey = null;
         surveyed = List.copyOf(growing);
         growing = null;
         rebuild(true);
      } else if (filling && rested()) {
         // The first walk of this folder: the charts fill in as it goes, while the panel waits for the end.
         surveyed = List.copyOf(growing);
         rebuild(false);
      } else {
         fire();
      }
   }

   private boolean rested() {
      if (calculating) return false;
      return !calculated || System.nanoTime() - finishedAt >= Math.max(REST_NANOS, REST * took);
   }

   /// Takes in the entries again, after the folder, the walk or the hidden files changed.
   private void rebuild(boolean push) {
      if (!shown && !active()) {
         drop();
         base = Base.EMPTY;
         counts = Map.of();
         if (push) panel.clearFilter();
         return;
      }
      request(true, push);
   }

   /// `push` also filters the panel.
   private void recount(boolean push) {
      request(false, push);
      // What was chosen shows at once, the counts follow.
      if (calculating) fire();
   }

   private void request(boolean newBase, boolean push) {
      wanted = true;
      wantedBase |= newBase;
      wantedPush |= push;
      if (!calculating) calculate();
   }

   /// Forgets the calculation under way and those asked for.
   private void drop() {
      epoch++;
      calculating = false;
      calculated = false;
      wanted = false;
      wantedBase = false;
      wantedPush = false;
   }

   private void calculate() {
      boolean newBase = wantedBase;
      boolean push = wantedPush;
      wanted = false;
      wantedBase = false;
      wantedPush = false;
      calculating = true;
      calculatingBase = newBase;
      long ticket = epoch;
      List<FileEntry> source = deep ? surveyed : panel.allEntries();
      Supplier<Counted> work = work(newBase, source);
      if ((newBase ? source : base.entries()).size() <= FEW) {
         long start = System.nanoTime();
         finished(ticket, work.get(), push, System.nanoTime() - start);
      } else {
         io.execute(() -> run(ticket, work, push));
      }
   }

   /// Everything it needs is read now, on `ui`, so that it can run elsewhere.
   private Supplier<Counted> work(boolean newBase, List<FileEntry> source) {
      Base before = base;
      Choices choices = choices();
      Path below = deep ? location : null;
      if (!newBase) return () -> Counted.of(before, choices, below);
      boolean all = hidden;
      return () -> anew(Base.of(source, all, below, clock.instant()), before, choices, below);
   }

   private static Counted anew(Base next, Base before, Choices choices, Path below) {
      return Counted.of(next, choices.withTypes(before.typeLabels(), next.typeLabels()), below);
   }

   private void run(long ticket, Supplier<Counted> work, boolean push) {
      long start = System.nanoTime();
      Counted result = null;
      try {
         result = work.get();
      } finally {
         // Also after a failure, or nothing would ever be calculated again.
         Counted found = result;
         long nanos = System.nanoTime() - start;
         ui.execute(() -> finished(ticket, found, push, nanos));
      }
   }

   private void finished(long ticket, Counted result, boolean push, long nanos) {
      if (ticket != epoch) return;
      calculating = false;
      calculated = true;
      finishedAt = System.nanoTime();
      took = nanos;
      if (result != null) {
         // The picks may have changed since, but still count in the columns of the types before.
         Map<String, Set<Integer>> remapped = Choices.remapped(picks, base.typeLabels(), result.base().typeLabels());
         picks.clear();
         picks.putAll(remapped);
         base = result.base().ordered(order);
         counts = result.counts();
         kept = result.passed().size();
         icicle = result.icicle();
         // Where a newer filter is asked for, this one would only be replaced.
         if (push && !wantedPush) push(result);
      }
      if (wanted && !calculating) calculate();
      fire();
   }

   private Choices choices() {
      return new Choices(name, extensions, picks, folders, bySize);
   }

   private void push(Counted result) {
      if (!active()) {
         panel.clearFilter();
         return;
      }
      Optional<List<FileEntry>> below = deep ? Optional.of(base.entries()) : Optional.empty();
      Set<FileEntry> passed = result.passed();
      panel.setFilter(new PanelFilter(below, passed::contains,
            result.choices().describe(base.dimensions(), location, deep)));
   }

   static Predicate<String> named(String text) {
      if (text.isEmpty()) return n -> true;
      if (text.indexOf('*') < 0 && text.indexOf('?') < 0) {
         String lower = text.toLowerCase(Locale.ROOT);
         return n -> n.toLowerCase(Locale.ROOT).contains(lower);
      }
      StringBuilder regex = new StringBuilder();
      for (char c : text.toCharArray()) {
         if (c == '*') regex.append(".*");
         else if (c == '?') regex.append('.');
         else regex.append(Pattern.quote(String.valueOf(c)));
      }
      Pattern pattern = Pattern.compile(regex.toString(), Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
      return n -> pattern.matcher(n).matches();
   }

   private void fire() {
      List.copyOf(listeners).forEach(Runnable::run);
   }
}
