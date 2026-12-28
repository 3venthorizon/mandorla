package com.devlambda.mandorla.core.settings;

import com.devlambda.mandorla.core.panel.Side;
import com.devlambda.mandorla.core.panel.Grouping;
import com.devlambda.mandorla.core.panel.Sort;
import com.devlambda.mandorla.core.server.Server;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.Properties;

/// Keeps the settings in a `.properties` file.
public final class PropertiesStore implements SettingsStore {

   private final Path file;

   public PropertiesStore(Path file) {
      this.file = file;
   }

   @Override
   public Settings load() {
      Properties p = new Properties();
      try (Reader reader = Files.newBufferedReader(file)) {
         p.load(reader);
      } catch (IOException | IllegalArgumentException e) {
         return Settings.DEFAULT;
      }
      return new Settings(panel(p, "left."), panel(p, "right."), constant(Side.class, p, "active", Side.LEFT),
            window(p), list(p.getProperty("recentCommands", "")), paths(p, "favourite."),
            paths(p, "recentFolder."), path(p.getProperty("editor")),
            constant(Settings.Theme.class, p, "theme", Settings.Theme.SYSTEM), servers(p), keyFiles(p),
            !"false".equals(p.getProperty("checkUpdates")), list(p.getProperty("charts", "")));
   }

   /// Written beside the old file first, so that a crash cannot leave half a file.
   @Override
   public synchronized void save(Settings settings) throws IOException {
      Properties p = new Properties();
      put(p, "left.", settings.left());
      put(p, "right.", settings.right());
      p.setProperty("active", settings.active().name());
      p.setProperty("recentCommands", String.join(",", settings.recentCommands()));
      put(p, "favourite.", settings.favourites());
      put(p, "recentFolder.", settings.recentFolders());
      settings.editor().ifPresent(e -> p.setProperty("editor", e.toString()));
      p.setProperty("theme", settings.theme().name());
      p.setProperty("checkUpdates", String.valueOf(settings.checkUpdates()));
      if (!settings.charts().isEmpty()) p.setProperty("charts", String.join(",", settings.charts()));
      for (int i = 0; i < settings.servers().size(); i++) {
         Server server = settings.servers().get(i);
         p.setProperty("server." + i, server.toString());
         Path key = settings.keyFiles().get(server);
         if (key != null) p.setProperty(keyFile(i), key.toString());
      }
      settings.window().ifPresent(w -> put(p, w));
      Files.createDirectories(file.toAbsolutePath().getParent());
      Path part = file.resolveSibling(file.getFileName() + ".part");
      try (Writer writer = Files.newBufferedWriter(part)) {
         p.store(writer, "Mandorla");
      }
      Files.move(part, file, StandardCopyOption.REPLACE_EXISTING);
   }

   private Settings.Panel panel(Properties p, String prefix) {
      Sort sort = new Sort(constant(Sort.Key.class, p, prefix + "sort", Sort.DEFAULT.key()),
            Boolean.parseBoolean(p.getProperty(prefix + "ascending", "true")));
      double treeWidth = number(p, prefix + "treeWidth").orElse(Settings.DEFAULT_TREE_WIDTH);
      return new Settings.Panel(path(p.getProperty(prefix + "folder")), sort,
            Boolean.parseBoolean(p.getProperty(prefix + "showHidden")),
            treeWidth > 0 ? treeWidth : Settings.DEFAULT_TREE_WIDTH,
            constant(Grouping.class, p, prefix + "grouping", Grouping.NONE));
   }

   private static Optional<Settings.Window> window(Properties p) {
      OptionalDouble x = number(p, "window.x");
      OptionalDouble y = number(p, "window.y");
      double width = number(p, "window.width").orElse(0);
      double height = number(p, "window.height").orElse(0);
      if (x.isEmpty() || y.isEmpty() || width <= 0 || height <= 0) return Optional.empty();
      return Optional.of(new Settings.Window(x.getAsDouble(), y.getAsDouble(), width, height,
            Boolean.parseBoolean(p.getProperty("window.maximized"))));
   }

   private Optional<Path> path(String text) {
      try {
         return Optional.ofNullable(text).map(file.getFileSystem()::getPath);
      } catch (IllegalArgumentException e) {
         return Optional.empty();
      }
   }

   private List<Path> paths(Properties p, String prefix) {
      List<Path> paths = new ArrayList<>();
      for (int i = 0; p.containsKey(prefix + i); i++) {
         path(p.getProperty(prefix + i)).ifPresent(paths::add);
      }
      return List.copyOf(paths);
   }

   private static List<Server> servers(Properties p) {
      List<Server> servers = new ArrayList<>();
      for (int i = 0; p.containsKey("server." + i); i++) {
         Server.parse(p.getProperty("server." + i)).ifPresent(servers::add);
      }
      return List.copyOf(servers);
   }

   private Map<Server, Path> keyFiles(Properties p) {
      Map<Server, Path> files = new HashMap<>();
      for (int i = 0; p.containsKey("server." + i); i++) {
         Optional<Path> key = path(p.getProperty(keyFile(i)));
         Server.parse(p.getProperty("server." + i)).ifPresent(s -> key.ifPresent(k -> files.put(s, k)));
      }
      return Map.copyOf(files);
   }

   private static String keyFile(int server) {
      return "server." + server + ".keyFile";
   }

   private static List<String> list(String text) {
      return Arrays.stream(text.split(","))
            .map(String::strip)
            .filter(s -> !s.isEmpty())
            .toList();
   }

   private static OptionalDouble number(Properties p, String key) {
      try {
         double value = Double.parseDouble(p.getProperty(key, ""));
         return Double.isFinite(value) ? OptionalDouble.of(value) : OptionalDouble.empty();
      } catch (NumberFormatException e) {
         return OptionalDouble.empty();
      }
   }

   private static <E extends Enum<E>> E constant(Class<E> type, Properties p, String key, E fallback) {
      try {
         return Enum.valueOf(type, p.getProperty(key, ""));
      } catch (IllegalArgumentException e) {
         return fallback;
      }
   }

   private static void put(Properties p, String prefix, Settings.Panel panel) {
      panel.folder().ifPresent(f -> p.setProperty(prefix + "folder", f.toString()));
      p.setProperty(prefix + "sort", panel.sort().key().name());
      p.setProperty(prefix + "ascending", String.valueOf(panel.sort().ascending()));
      p.setProperty(prefix + "showHidden", String.valueOf(panel.showHidden()));
      p.setProperty(prefix + "treeWidth", String.valueOf(panel.treeWidth()));
      p.setProperty(prefix + "grouping", panel.grouping().name());
   }

   private static void put(Properties p, String prefix, List<Path> paths) {
      for (int i = 0; i < paths.size(); i++) {
         p.setProperty(prefix + i, paths.get(i).toString());
      }
   }

   private static void put(Properties p, Settings.Window window) {
      p.setProperty("window.x", String.valueOf(window.x()));
      p.setProperty("window.y", String.valueOf(window.y()));
      p.setProperty("window.width", String.valueOf(window.width()));
      p.setProperty("window.height", String.valueOf(window.height()));
      p.setProperty("window.maximized", String.valueOf(window.maximized()));
   }
}
