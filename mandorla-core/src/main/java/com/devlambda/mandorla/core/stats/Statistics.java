package com.devlambda.mandorla.core.stats;

import com.devlambda.mandorla.core.fs.FileEntry;
import com.devlambda.mandorla.core.fs.FileKind;
import com.devlambda.mandorla.core.panel.PanelFilter;
import com.devlambda.mandorla.core.panel.PanelListener.Change;
import com.devlambda.mandorla.core.panel.PanelModel;
import com.devlambda.mandorla.core.stats.AgeDimension.Time;
import com.devlambda.mandorla.core.stats.Survey.Progress;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/// The statistics of one panel's folder, and the filter chosen in them, which the panel shows. Each dimension counts
/// the entries that the boxes and all *other* dimensions let through, as crossfilter does, so that a brushed one shows
/// what widening its brush would add. The folder picked in the icicle is one more such dimension.
///
/// All methods must be called on the `ui` thread.
public final class Statistics {

   /// The dimensions in the order they are shown at first.
   public static final List<String> ORDER = List.of("size", "type", "modified", "created", "accessed", "depth");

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

   private List<FileEntry> base = List.of();
   private long baseBytes;
   private List<Path> baseFolders = List.of();
   private List<Dimension> dimensions = List.of();
   private List<String> typeLabels = List.of();
   private int[][] columns = new int[0][];
   private final Map<String, int[]> counts = new HashMap<>();
   private List<FileEntry> forIcicle = List.of();
   private int kept;
   private Icicle icicle;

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
         resurvey();
         return;
      }
      cancelSurvey();
      surveyed = List.of();
      progress = null;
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
      return dimensions;
   }

   public List<String> order() {
      return order;
   }

   /// Ids that are not in `ids` keep their place after them.
   public void setOrder(List<String> ids) {
      List<String> next = new ArrayList<>(ids.stream().filter(ORDER::contains).distinct().toList());
      ORDER.stream().filter(id -> !next.contains(id)).forEach(next::add);
      if (next.equals(order)) return;
      order = List.copyOf(next);
      rebuild(false);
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

   public void setFolders(Set<Path> picked) {
      folders.clear();
      folders.addAll(picked);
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
      bySize = next;
      icicle = null;
      fire();
   }

   /// Of the folders below the panel's folder, while subfolders are taken in.
   public Optional<Icicle> icicle() {
      if (!deep || location == null) return Optional.empty();
      if (icicle == null) icicle = Icicle.of(location, forIcicle, baseFolders, bySize);
      return Optional.of(icicle);
   }

   /// What the statistics count, before any filter.
   public int total() {
      return base.size();
   }

   public long totalBytes() {
      return baseBytes;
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
      List<String> parts = new ArrayList<>();
      if (!name.isBlank()) parts.add("\"" + name.strip() + "\"");
      List<String> wanted = wantedExtensions();
      if (!wanted.isEmpty()) parts.add(String.join(" ", wanted.stream().map(e -> "." + e).toList()));
      for (Dimension dimension : dimensions) {
         Set<Integer> picked = picks(dimension);
         if (!picked.isEmpty()) parts.add(dimension.prefix() + dimension.describe(picked));
      }
      if (!folders.isEmpty()) {
         parts.add("in " + String.join(", ", folders.stream().map(f -> location.relativize(f).toString()).toList()));
      }
      if (deep) parts.add("with subfolders");
      return String.join(" · ", parts);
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
         surveyed = List.of();
         progress = null;
         folders.clear();
         if (carrying) {
            carrying = false;
            deep = true;
            resurvey();
            return;
         }
         deep = false;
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
      } else if (filling) {
         // The first walk of this folder: the charts fill in as it goes, while the panel waits for the end.
         surveyed = List.copyOf(growing);
         rebuild(false);
      } else {
         fire();
      }
   }

   /// Takes in the entries again, after the folder, the walk or the hidden files changed.
   private void rebuild(boolean push) {
      if (!shown && !active()) {
         base = List.of();
         columns = new int[0][];
         if (push) panel.clearFilter();
         return;
      }
      List<FileEntry> source = deep ? surveyed : panel.allEntries();
      base = hidden ? source : source.stream().filter(e -> !e.hidden()).toList();
      if (deep && location != null) base = sized(base, location);
      baseBytes = base.stream().filter(e -> !e.directory()).mapToLong(FileEntry::size).sum();
      baseFolders = base.stream().filter(FileEntry::directory).map(FileEntry::path).toList();
      Instant now = clock.instant();
      TypeDimension type = TypeDimension.of(base);
      remapTypes(type.labels());
      List<Dimension> all = new ArrayList<>(List.of(new SizeDimension(deep), type, new AgeDimension(Time.MODIFIED, now),
            new AgeDimension(Time.CREATED, now), new AgeDimension(Time.ACCESSED, now)));
      if (deep && location != null) all.add(new DepthDimension(location));
      dimensions = all.stream().sorted((a, b) -> order.indexOf(a.id()) - order.indexOf(b.id())).toList();
      columns = new int[dimensions.size()][];
      for (int d = 0; d < dimensions.size(); d++) {
         Dimension dimension = dimensions.get(d);
         int[] of = new int[base.size()];
         for (int i = 0; i < of.length; i++) {
            of[i] = dimension.column(base.get(i));
         }
         columns[d] = of;
      }
      recount(push);
   }

   /// `entries` with each folder as large as all the files of `entries` below it, as they are counted.
   static List<FileEntry> sized(List<FileEntry> entries, Path root) {
      Map<Path, Long> totals = new HashMap<>();
      for (FileEntry entry : entries) {
         if (entry.directory()) continue;
         for (Path folder = entry.path().getParent(); folder != null && !folder.equals(root);
               folder = folder.getParent()) {
            totals.merge(folder, entry.size(), Long::sum);
         }
      }
      List<FileEntry> sized = new ArrayList<>(entries.size());
      for (FileEntry e : entries) {
         sized.add(e.directory() ? new FileEntry(e.path(), e.name(), true, e.link(), totals.getOrDefault(e.path(), 0L),
               e.modified(), e.hidden(), e.unix(), e.created(), e.accessed()) : e);
      }
      return sized;
   }

   /// Types are chosen anew from what is counted: picks follow their label.
   private void remapTypes(List<String> labels) {
      Set<Integer> picked = picks.get("type");
      if (picked != null) {
         Set<Integer> next = new HashSet<>();
         picked.stream().filter(i -> i < typeLabels.size()).map(typeLabels::get).map(labels::indexOf)
               .filter(i -> i >= 0).forEach(next::add);
         if (next.isEmpty()) picks.remove("type");
         else picks.put("type", Set.copyOf(next));
      }
      typeLabels = labels;
   }

   private void recount(boolean push) {
      int size = dimensions.size();
      boolean[][] allowed = new boolean[size][];
      int[][] next = new int[size][];
      for (int d = 0; d < size; d++) {
         Dimension dimension = dimensions.get(d);
         next[d] = new int[dimension.columns()];
         Set<Integer> picked = picks(dimension);
         if (picked.isEmpty()) continue;
         allowed[d] = new boolean[dimension.columns()];
         for (int column : picked) {
            if (column >= 0 && column < dimension.columns()) allowed[d][column] = true;
         }
      }
      Predicate<FileEntry> boxes = boxes();
      Set<FileEntry> passed = Collections.newSetFromMap(new IdentityHashMap<>());
      List<FileEntry> icicleEntries = new ArrayList<>();
      for (int i = 0; i < base.size(); i++) {
         FileEntry entry = base.get(i);
         if (!boxes.test(entry)) continue;
         int failed = -1;
         int failures = 0;
         for (int d = 0; d < size && failures < 2; d++) {
            int column = columns[d][i];
            if (column < 0 || allowed[d] != null && !allowed[d][column]) {
               failed = d;
               failures++;
            }
         }
         boolean inFolder = inFolders(entry);
         if (!inFolder) failures++;
         if (failures == 0) {
            passed.add(entry);
            icicleEntries.add(entry);
            for (int d = 0; d < size; d++) {
               if (columns[d][i] >= 0) next[d][columns[d][i]]++;
            }
         } else if (failures == 1 && inFolder) {
            int column = columns[failed][i];
            if (column >= 0) next[failed][column]++;
         } else if (failures == 1) {
            icicleEntries.add(entry);
         }
      }
      counts.clear();
      for (int d = 0; d < size; d++) {
         counts.put(dimensions.get(d).id(), next[d]);
      }
      kept = passed.size();
      forIcicle = icicleEntries;
      icicle = null;
      if (push) push(passed);
      fire();
   }

   private void push(Set<FileEntry> passed) {
      if (!active()) {
         panel.clearFilter();
         return;
      }
      Optional<List<FileEntry>> below = deep ? Optional.of(base) : Optional.empty();
      panel.setFilter(new PanelFilter(below, passed::contains, describe()));
   }

   private boolean inFolders(FileEntry entry) {
      if (folders.isEmpty()) return true;
      for (Path folder : folders) {
         if (entry.path().startsWith(folder) && !entry.path().equals(folder)) return true;
      }
      return false;
   }

   private Predicate<FileEntry> boxes() {
      Predicate<String> named = named(name.strip());
      Set<String> wanted = Set.copyOf(wantedExtensions());
      if (wanted.isEmpty()) return e -> named.test(e.name());
      return e -> !e.directory() && wanted.contains(FileKind.extension(e.name())) && named.test(e.name());
   }

   private List<String> wantedExtensions() {
      return Arrays.stream(extensions.split("[\\s,;]+"))
            .map(e -> e.replaceFirst("^\\*?\\.+", "").toLowerCase(Locale.ROOT))
            .filter(e -> !e.isEmpty())
            .distinct()
            .toList();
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
