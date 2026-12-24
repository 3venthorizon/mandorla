package com.devlambda.mandorla.app;

import com.devlambda.mandorla.core.settings.SystemChoice;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

/// Makes the app open folders on Linux, as the program for `inode/directory`: for the desktop, "Home folder"
/// keys and any program that opens a folder with `xdg-open`. `gio` of GLib, which the packages need anyway, writes
/// it to the user's own `mimeapps.list`, so no administrator is needed; `xdg-mime` cannot be used, as outside some
/// desktops it reads the choice from elsewhere than it writes it. The one it replaces is remembered, and comes
/// back when this is switched off.
final class DefaultFileManager implements SystemChoice {

   /// As jpackage names it: package and launcher. The `.deb` and `.rpm` install it; the `.tar.gz` does not.
   static final String DESKTOP_FILE = "mandorla-mandorla.desktop";
   private static final String FOLDER_TYPE = "inode/directory";
   private static final String DEFAULT_LINE = "Default application for ";
   private static final long TIMEOUT_SECONDS = 10;

   private final Path previous;

   private DefaultFileManager(Path previous) {
      this.previous = previous;
   }

   /// Only where a package has installed the desktop file, and `gio` is there to use it.
   static Optional<SystemChoice> find(Path settingsFolder) {
      String launcher = System.getProperty("jpackage.app-path");
      if (launcher == null || !System.getProperty("os.name").equals("Linux")) return Optional.empty();
      Path desktopFile = Path.of(launcher).getParent().resolveSibling("lib").resolve(DESKTOP_FILE);
      if (!Files.exists(desktopFile) || !onPath("gio")) return Optional.empty();
      return Optional.of(new DefaultFileManager(settingsFolder.resolve("file-manager-before")));
   }

   @Override
   public String name() {
      return "Default file manager";
   }

   @Override
   public String explanation() {
      return "Folders opened by the desktop and other programs open in Mandorla Commander";
   }

   @Override
   public boolean isOn() throws IOException {
      return current().filter(DESKTOP_FILE::equals).isPresent();
   }

   @Override
   public void set(boolean on) throws IOException {
      Optional<String> current = current();
      boolean ours = current.filter(DESKTOP_FILE::equals).isPresent();
      if (on && !ours) switchOn(current);
      else if (!on && ours) switchOff();
   }

   private void switchOn(Optional<String> current) throws IOException {
      Files.createDirectories(previous.getParent());
      if (current.isEmpty()) Files.deleteIfExists(previous);
      else Files.writeString(previous, current.get());
      makeDefault(DESKTOP_FILE);
   }

   private void switchOff() throws IOException {
      Optional<String> before = Optional.empty();
      if (Files.exists(previous)) before = Optional.of(Files.readString(previous).strip());
      if (before.filter(b -> !b.isEmpty()).isPresent()) makeDefault(before.get());
      else forget(userList());
      Files.deleteIfExists(previous);
      // Without a default of the system's own, GLib takes the first that can open folders, which may be this.
      String now = gio("mime", FOLDER_TYPE);
      if (defaultIn(now).filter(DESKTOP_FILE::equals).isEmpty()) return;
      Optional<String> other = registeredIn(now).stream()
            .filter(d -> !d.equals(DESKTOP_FILE))
            .findFirst();
      if (other.isPresent()) makeDefault(other.get());
   }

   private static Optional<String> current() throws IOException {
      return defaultIn(gio("mime", FOLDER_TYPE));
   }

   private static void makeDefault(String desktopFile) throws IOException {
      gio("mime", FOLDER_TYPE, desktopFile);
   }

   /// What `gio mime` names as the default, in English.
   static Optional<String> defaultIn(String output) {
      return output.lines()
            .filter(l -> l.startsWith(DEFAULT_LINE))
            .findFirst()
            .map(l -> l.substring(l.lastIndexOf(": ") + 2).strip())
            .filter(d -> !d.isEmpty());
   }

   /// The programs that `gio mime` lists as able to open the type.
   static List<String> registeredIn(String output) {
      List<String> found = new ArrayList<>();
      boolean registered = false;
      List<String> lines = output.lines()
            .toList();
      for (String line : lines) {
         if (!line.startsWith("\t")) registered = line.startsWith("Registered applications");
         else if (registered) found.add(line.strip());
      }
      return found;
   }

   /// With nothing to go back to, only this app's entry goes, and the system's default applies again.
   private static void forget(Path list) throws IOException {
      if (Files.exists(list)) Files.writeString(list, without(Files.readString(list), DESKTOP_FILE));
   }

   /// `text` of a `mimeapps.list` without `desktopFile` as default for folders.
   static String without(String text, String desktopFile) {
      StringBuilder result = new StringBuilder();
      boolean defaults = false;
      for (String line : text.split("\n", -1)) {
         String trimmed = line.strip();
         if (trimmed.startsWith("[")) defaults = "[Default Applications]".equals(trimmed);
         if (defaults && trimmed.startsWith(FOLDER_TYPE + "=")) {
            List<String> kept = new ArrayList<>(List.of(trimmed.substring(FOLDER_TYPE.length() + 1).split(";")));
            kept.removeIf(d -> d.isBlank() || d.equals(desktopFile));
            if (!kept.isEmpty()) result.append(FOLDER_TYPE).append('=').append(String.join(";", kept)).append(";\n");
         } else {
            result.append(line).append('\n');
         }
      }
      return result.isEmpty() ? "" : result.substring(0, result.length() - 1);
   }

   private static Path userList() {
      String config = System.getenv("XDG_CONFIG_HOME");
      Path folder;
      if (config == null || config.isBlank()) folder = Path.of(System.getProperty("user.home"), ".config");
      else folder = Path.of(config);
      return folder.resolve("mimeapps.list");
   }

   /// In English, as the answer is read.
   private static String gio(String... arguments) throws IOException {
      List<String> command = new ArrayList<>(List.of("gio"));
      command.addAll(List.of(arguments));
      ProcessBuilder builder = new ProcessBuilder(command).redirectErrorStream(true);
      builder.environment().put("LC_ALL", "C.UTF-8");
      Process process = builder.start();
      try {
         String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
         if (!process.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
            process.destroy();
            throw new IOException("gio did not answer");
         }
         if (process.exitValue() != 0) throw new IOException("gio failed: " + output.strip());
         return output;
      } catch (InterruptedException e) {
         Thread.currentThread().interrupt();
         throw new IOException(e);
      }
   }

   private static boolean onPath(String program) {
      String path = System.getenv("PATH");
      return path != null && Stream.of(path.split(File.pathSeparator))
            .anyMatch(folder -> !folder.isEmpty() && Files.isExecutable(Path.of(folder, program)));
   }
}
