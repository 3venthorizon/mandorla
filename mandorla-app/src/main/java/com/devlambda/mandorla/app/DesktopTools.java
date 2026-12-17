package com.devlambda.mandorla.app;

import com.devlambda.mandorla.core.tools.Tools;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

/// Opens with the program that the OS associates with a file.
///
/// Edits with the editor from the settings, or else VS Code, or else the system's plain text editor, but
/// never with the associated program: for a script, that would run it.
final class DesktopTools implements Tools {

   private static final String OS = System.getProperty("os.name");
   private static final boolean WINDOWS = OS.startsWith("Windows");
   private static final boolean MAC = OS.startsWith("Mac");

   /// There is no common way to ask a Linux desktop for its editor or terminal, so the usual ones are tried.
   private static final List<List<String>> LINUX_EDITORS = List.of(List.of("gnome-text-editor"), List.of("gedit"),
         List.of("kate"), List.of("mousepad"), List.of("xed"));
   private static final List<List<String>> LINUX_TERMINALS = List.of(List.of("x-terminal-emulator"),
         List.of("gnome-terminal"), List.of("ptyxis", "--new-window"), List.of("konsole"), List.of("xfce4-terminal"),
         List.of("xterm"));

   private final Supplier<Optional<Path>> editor;

   DesktopTools(Supplier<Optional<Path>> editor) {
      this.editor = editor;
   }

   @Override
   public void open(Path file) throws IOException {
      if (WINDOWS) {
         WindowsShell.open(file);
      } else {
         start(file.getParent(), List.of(MAC ? "open" : "xdg-open"), List.of(file.toString()));
      }
   }

   @Override
   public void edit(List<Path> files) throws IOException {
      Path folder = files.getFirst().getParent();
      List<String> names = files.stream().map(Path::toString).toList();
      Optional<Path> program = editor.get().or(DesktopTools::visualStudioCode);
      if (program.isPresent()) {
         start(folder, List.of(program.get().toString()), names);
      } else if (WINDOWS) {
         for (String name : names) {
            start(folder, List.of("notepad.exe"), List.of(name));
         }
      } else {
         startFirst(folder, MAC ? List.of(List.of("open", "-t")) : LINUX_EDITORS, names);
      }
   }

   /// The editor that `edit` uses when none is chosen.
   String automaticEditor() {
      if (visualStudioCode().isPresent()) {
         return "Visual Studio Code";
      }
      return WINDOWS ? "Notepad" : "Text editor";
   }

   /// The folder is passed as the working directory only, because `wt` gives some characters in arguments a
   /// meaning of their own.
   @Override
   public void openTerminal(Path folder) throws IOException {
      if (!Files.isDirectory(folder)) {
         throw new NoSuchFileException(folder.toString());
      }
      if (MAC) {
         start(folder, List.of("open", "-a", "Terminal"), List.of("."));
      } else if (WINDOWS) {
         startFirst(folder, List.of(List.of("wt.exe", "-d", "."), List.of("cmd.exe", "/c", "start", "powershell.exe")),
               List.of());
      } else {
         startFirst(folder, LINUX_TERMINALS, List.of());
      }
   }

   private static void startFirst(Path folder, List<List<String>> candidates, List<String> arguments)
         throws IOException {
      IOException failure = null;
      for (List<String> command : candidates) {
         try {
            start(folder, command, arguments);
            return;
         } catch (IOException e) {
            failure = e;
         }
      }
      throw failure;
   }

   private static void start(Path folder, List<String> program, List<String> arguments) throws IOException {
      List<String> command = new ArrayList<>(program);
      command.addAll(arguments);
      ProcessBuilder builder = new ProcessBuilder(command).directory(folder.toFile())
            .redirectOutput(ProcessBuilder.Redirect.DISCARD)
            .redirectError(ProcessBuilder.Redirect.DISCARD);
      // Inherited when the app itself is started from VS Code; it would keep the editor's window from opening.
      builder.environment().remove("ELECTRON_RUN_AS_NODE");
      builder.start();
   }

   /// Its folder on the search path holds only a batch file, and file names are not safe in the arguments of one.
   private static Optional<Path> visualStudioCode() {
      String script = WINDOWS ? "code.cmd" : "code";
      return Arrays.stream(System.getenv().getOrDefault("PATH", "").split(File.pathSeparator))
            .filter(f -> !f.isBlank())
            .map(f -> new File(f.replace("\"", ""), script))
            .filter(File::isFile)
            .map(f -> WINDOWS ? new File(f.getParentFile().getParentFile(), "Code.exe") : f)
            .filter(File::isFile)
            .map(File::toPath)
            .findFirst();
   }
}
