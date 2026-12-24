package com.devlambda.mandorla.ui.view;

import com.devlambda.mandorla.core.command.CommandRegistry;
import com.devlambda.mandorla.core.command.DefaultCommands;
import com.devlambda.mandorla.core.fs.DosFlag;
import com.devlambda.mandorla.core.fs.FileEntry;
import com.devlambda.mandorla.core.fs.FileKind;
import com.devlambda.mandorla.core.fs.UnixAttributes;
import com.devlambda.mandorla.core.operation.Job;
import com.devlambda.mandorla.core.operation.PropertyChange;
import com.devlambda.mandorla.core.operation.Prompts;
import com.devlambda.mandorla.core.panel.PanelListener.Change;
import com.devlambda.mandorla.core.panel.PanelModel;
import com.devlambda.mandorla.core.panel.Side;
import com.devlambda.mandorla.core.panel.Workspace;
import com.devlambda.mandorla.core.properties.FileProperties;
import com.devlambda.mandorla.core.properties.FolderTotals;
import com.devlambda.mandorla.core.properties.FolderTotals.Totals;
import com.devlambda.mandorla.core.properties.PropertyReader;
import com.devlambda.mandorla.core.properties.Summary;
import com.devlambda.mandorla.core.properties.Summary.Setting;
import com.devlambda.mandorla.ui.Formats;
import com.devlambda.mandorla.ui.icon.IconSet;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.css.PseudoClass;
import javafx.geometry.VPos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.CancellationException;
import java.util.concurrent.Executor;
import java.util.function.Consumer;
import java.util.function.Function;

/// Shows the properties of what the active panel's commands act on, over the list of the other panel: of one
/// entry, or a summary of the marked ones. Some can be changed here; each change is a job, so it can be undone.
/// The keyboard stays with the panel: nothing in here takes the focus.
public final class PropertiesView implements OppositePane.Sheet {

   private static final PseudoClass SELECTED = PseudoClass.getPseudoClass("selected");
   private static final PseudoClass MIXED = PseudoClass.getPseudoClass("mixed");
   private static final String COUNTING = "  ·  counting…";

   private final Workspace workspace;
   private final CommandRegistry registry;
   private final OppositePane pane;
   private final PropertyReader reader;
   private final Prompts prompts;
   private final Consumer<Job> jobs;
   private final IconSet icons;
   private final Executor io;
   private final Executor ui;
   private final VBox root = new VBox();
   private final StackPane symbol = new StackPane();
   private final Label name = new Label();
   private final Label details = new Label();
   private final Button rename = new Button();
   private final GridPane body = new GridPane();
   private final ReadOnlyBooleanWrapper open = new ReadOnlyBooleanWrapper();
   private List<FileEntry> shown;
   private boolean loading;
   /// Counts openings, so that entries that never finish loading cannot block the pane for good.
   private int opening;
   /// Counts refreshes of the panel: after a change, its entries may be equal but their properties are not.
   private int generation;
   private int shownGeneration;
   /// Counts the countings of folders started, so that the others stop.
   private volatile int counting;
   private int row;

   PropertiesView(Workspace workspace, CommandRegistry registry, OppositePane pane, PropertyReader reader,
         Prompts prompts, Consumer<Job> jobs, IconSet icons, Executor io, Executor ui) {
      this.workspace = workspace;
      this.registry = registry;
      this.pane = pane;
      this.reader = reader;
      this.prompts = prompts;
      this.jobs = jobs;
      this.icons = icons;
      this.io = io;
      this.ui = ui;
      for (Side side : Side.values()) {
         workspace.panel(side).addListener(this::panelChanged);
      }
      registry.register(registry.find(DefaultCommands.PROPERTIES).orElseThrow()
            .implemented(w -> true, w -> pane.toggle(this)));

      name.getStyleClass().add("properties-name");
      name.setMaxWidth(Double.MAX_VALUE);
      HBox.setHgrow(name, Priority.ALWAYS);
      details.getStyleClass().add("preview-details");
      details.setMinWidth(Label.USE_PREF_SIZE);
      headerButton(rename, "rename", "Rename", () -> run(DefaultCommands.RENAME));
      Button close = new Button();
      headerButton(close, "close", "Close", () -> pane.toggle(this));
      HBox header = new HBox(symbol, name, details, rename, close);
      header.getStyleClass().add("preview-header");
      body.getStyleClass().add("properties-body");
      ColumnConstraints labels = new ColumnConstraints();
      labels.setMinWidth(110);
      ColumnConstraints values = new ColumnConstraints();
      values.setHgrow(Priority.ALWAYS);
      body.getColumnConstraints().setAll(labels, values);
      ScrollPane scroll = new ScrollPane(body);
      scroll.getStyleClass().add("properties-scroll");
      scroll.setFitToWidth(true);
      scroll.setFocusTraversable(false);
      scroll.setMinSize(0, 0);
      VBox.setVgrow(scroll, Priority.ALWAYS);
      root.getStyleClass().add("properties");
      root.setMinSize(0, 0);
      root.getChildren().addAll(header, scroll);
   }

   ReadOnlyBooleanProperty openProperty() {
      return open.getReadOnlyProperty();
   }

   @Override
   public Node node() {
      return root;
   }

   @Override
   public void setOpen(boolean open) {
      this.open.set(open);
      opening++;
      counting++;
      loading = false;
      shown = null;
      clear();
   }

   @Override
   public void placed() {
      load();
   }

   private void panelChanged(PanelModel panel, Change change) {
      if (!open.get() || panel != workspace.active() || change == Change.LOCATION) return;
      if (change == Change.ENTRIES) generation++;
      load();
   }

   private List<FileEntry> wanted() {
      return workspace.active().selection();
   }

   /// Loads one selection at a time, as a server may answer slowly.
   private void load() {
      List<FileEntry> entries = wanted();
      if (loading || entries.equals(shown) && shownGeneration == generation) return;
      if (entries.isEmpty()) {
         counting++;
         shown = entries;
         shownGeneration = generation;
         clear();
         return;
      }
      loading = true;
      int ticket = opening;
      int seen = generation;
      io.execute(() -> read(entries, ticket, seen));
   }

   private void read(List<FileEntry> entries, int ticket, int seen) {
      Object result;
      try {
         result = entries.size() == 1 ? reader.read(entries.getFirst()) : reader.summarize(entries);
      } catch (IOException | RuntimeException e) {
         result = e;
      }
      Object read = result;
      ui.execute(() -> loaded(entries, read, ticket, seen));
   }

   private void loaded(List<FileEntry> entries, Object result, int ticket, int seen) {
      if (ticket != opening) return;
      loading = false;
      if (seen != generation || !entries.equals(wanted())) {
         load();
         return;
      }
      shown = entries;
      shownGeneration = seen;
      counting++;
      clear();
      switch (result) {
         case FileProperties properties -> show(properties);
         case Summary summary -> show(summary);
         default -> {
            symbol.getChildren().add(icons.icon("warning", 18));
            name.setText(entries.size() == 1 ? entries.getFirst().name() : entries.size() + " items");
            section("Cannot be read");
         }
      }
   }

   private void clear() {
      symbol.getChildren().clear();
      name.setText("");
      details.setText("");
      rename.setVisible(false);
      body.getChildren().clear();
      row = 0;
   }

   private void show(FileProperties p) {
      FileEntry entry = p.entry();
      List<FileEntry> entries = List.of(entry);
      symbol.getChildren().add(icons.icon(FileKind.of(entry).icon(), 18));
      name.setText(entry.name());
      details.setText(kind(entry));
      rename.setVisible(!workspace.active().readOnly()
            && workspace.active().cursorEntry().filter(entry::equals).isPresent());

      section("General");
      Path folder = entry.path().getParent();
      if (folder != null) value("Folder", folder.toString());
      p.target().ifPresent(t -> value("Link to", t));
      if (entry.directory()) {
         count(entries, value("Contains", "counting…"), value("Size", "counting…"), 0);
      } else {
         value("Size", Formats.exactSize(p.size()));
      }
      p.type().ifPresent(t -> value("Type", t));

      section("Times");
      p.created().ifPresent(t -> value("Created", Formats.dateTime(t)));
      line("Modified", button(Formats.dateTime(p.modified()), "edit", () -> editModified(entries, p.modified())));
      p.accessed().ifPresent(t -> value("Accessed", Formats.dateTime(t)));
      p.changed().ifPresent(t -> value("Changed", Formats.dateTime(t)));

      if (p.owner().isPresent() || p.unix().isPresent() || p.flags().isPresent()) section("Access");
      p.owner().ifPresent(o -> value("Owner", o));
      p.unix().ifPresent(u -> value("Group", u.group()));
      if (p.unix().isPresent() && !entry.link()) line("Permissions", permissions(p.unix().get()));
      p.flags().ifPresent(set -> line("Attributes",
            flags(entries, flag -> set.contains(flag) ? Setting.ON : Setting.OFF)));

      if (!p.details().isEmpty()) section("Details");
      p.details().forEach(d -> value(d.label(), d.value()).getStyleClass().add("mono"));
   }

   private void show(Summary s) {
      List<FileEntry> entries = s.entries();
      symbol.getChildren().add(icons.icon("check", 18));
      name.setText(entries.size() + " items");
      details.setText(amount(s.files(), "file") + (s.folders() == 0 ? "" : ", " + amount(s.folders(), "folder")));

      section("General");
      value("Folder", String.valueOf(workspace.active().location()));
      List<FileEntry> folders = entries.stream()
            .filter(FileEntry::directory)
            .toList();
      if (folders.isEmpty()) {
         value("Size", Formats.exactSize(s.size()));
      } else {
         count(folders, value("Contains", "counting…"), value("Size", "counting…"), s.size());
      }

      section("Times");
      String earliest = Formats.dateTime(s.earliest());
      String latest = Formats.dateTime(s.latest());
      String range = earliest.equals(latest) ? latest : earliest + "  –  " + latest;
      line("Modified", button(range, "edit", () -> editModified(entries, s.latest())));

      boolean linked = entries.stream()
            .anyMatch(FileEntry::link);
      boolean unix = !linked && !s.unix().isEmpty();
      if (unix || !s.flags().isEmpty()) section("Access");
      if (unix) {
         long modes = s.unix().stream()
               .map(UnixAttributes::mode)
               .distinct()
               .count();
         boolean same = modes == 1;
         line("Permissions", same ? permissions(s.unix().getFirst()) : button("Differ", "lock", this::permissions));
      }
      if (!s.flags().isEmpty()) line("Attributes", flags(entries, flag -> s.flag(flag).orElse(Setting.OFF)));
   }

   private static String kind(FileEntry entry) {
      if (entry.directory()) return entry.link() ? "Link to a folder" : "Folder";
      if (entry.link()) return "Link";
      int dot = entry.name().lastIndexOf('.');
      if (dot <= 0 || dot == entry.name().length() - 1) return "File";
      return entry.name().substring(dot + 1).toUpperCase(Locale.ROOT) + " file";
   }

   private static String amount(long n, String noun) {
      return String.format(Locale.ENGLISH, "%,d %s%s", n, noun, n == 1 ? "" : "s");
   }

   /// Counts what the folders hold, showing the totals as they grow. `files` is the size of the other entries.
   private void count(List<FileEntry> folders, Label contains, Label size, long files) {
      int ticket = ++counting;
      List<Path> paths = folders.stream()
            .map(FileEntry::path)
            .toList();
      contains.getStyleClass().add("dim");
      size.getStyleClass().add("dim");
      Consumer<Totals> progress = t -> ui.execute(() -> counted(t, ticket, contains, size, files));
      io.execute(() -> countInBackground(paths, ticket, progress));
   }

   private void countInBackground(List<Path> paths, int ticket, Consumer<Totals> progress) {
      try {
         FolderTotals.count(paths, () -> counting != ticket, progress);
      } catch (CancellationException _) {
         // Another selection is shown now.
      }
   }

   private void counted(Totals t, int ticket, Label contains, Label size, long files) {
      if (ticket != counting) return;
      String unreadable = t.unreadable() == 0 ? "" : ", " + t.unreadable() + " not readable";
      contains.setText(amount(t.files(), "file") + ", " + amount(t.folders(), "folder") + unreadable);
      size.setText(Formats.exactSize(files + t.bytes()) + (t.complete() ? "" : COUNTING));
      if (t.complete()) {
         contains.getStyleClass().remove("dim");
         size.getStyleClass().remove("dim");
      }
   }

   private Node permissions(UnixAttributes unix) {
      Button button = button(unix.symbolic() + "  " + unix.octal(), "lock", this::permissions);
      button.getStyleClass().add("mono");
      return button;
   }

   private void permissions() {
      run(DefaultCommands.PERMISSIONS);
   }

   /// Filled where set, tinted where the entries differ. A click sets a flag that is not set on all of them.
   private Node flags(List<FileEntry> entries, Function<DosFlag, Setting> setting) {
      HBox box = new HBox();
      box.getStyleClass().add("property-flags");
      for (DosFlag flag : DosFlag.values()) {
         Setting now = setting.apply(flag);
         Button button = button(flag.label(), null, () -> change(entries, new PropertyChange.Flag(flag,
               now != Setting.ON)));
         button.pseudoClassStateChanged(SELECTED, now == Setting.ON);
         button.pseudoClassStateChanged(MIXED, now == Setting.MIXED);
         box.getChildren().add(button);
      }
      return box;
   }

   private void editModified(List<FileEntry> entries, Instant current) {
      String what = entries.size() == 1 ? entries.getFirst().name() : entries.size() + " items";
      prompts.modified(workspace.activeSide(), "Modified time of " + what, current,
            time -> change(entries, new PropertyChange.Modified(time)));
   }

   private void change(List<FileEntry> entries, PropertyChange change) {
      jobs.accept(Job.properties(workspace.activeSide(),
            entries.stream()
                  .map(FileEntry::path)
                  .toList(), change));
   }

   private void run(String command) {
      registry.find(command).ifPresent(c -> c.run(workspace));
   }

   private void section(String title) {
      Label label = new Label(title);
      label.getStyleClass().add("property-section");
      body.add(label, 0, row++, 2, 1);
   }

   private Label value(String label, String text) {
      Label value = new Label(text);
      value.getStyleClass().add("property-value");
      value.setWrapText(true);
      line(label, value);
      return value;
   }

   private void line(String label, Node value) {
      Label title = new Label(label);
      title.getStyleClass().add("property-label");
      GridPane.setValignment(title, VPos.TOP);
      body.addRow(row++, title, value);
   }

   private Button button(String text, String icon, Runnable action) {
      Button button = new Button(text);
      button.getStyleClass().add("property-button");
      Optional.ofNullable(icon).ifPresent(i -> button.setGraphic(icons.icon(i, 13)));
      button.setFocusTraversable(false);
      button.setOnAction(e -> action.run());
      // Every one changes something, which cannot be done in an archive.
      button.setDisable(workspace.active().readOnly());
      return button;
   }

   private void headerButton(Button button, String icon, String tip, Runnable action) {
      button.setGraphic(icons.icon(icon, 14));
      button.getStyleClass().add("preview-close");
      button.setFocusTraversable(false);
      button.setTooltip(new Tooltip(tip));
      button.setOnAction(e -> action.run());
      button.managedProperty().bind(button.visibleProperty());
   }
}
