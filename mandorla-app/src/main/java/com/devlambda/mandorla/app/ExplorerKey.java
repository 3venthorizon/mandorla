package com.devlambda.mandorla.app;

import com.devlambda.mandorla.core.settings.SystemChoice;

import java.io.IOException;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.Optional;

/// Makes Win+E open `launcher` in place of File Explorer. Win+E runs the command of "This PC", which the user may
/// override in their own part of the registry: that needs no administrator, and other file managers do the same.
/// `packaging/installer.wxi` writes and removes the same values.
final class ExplorerKey implements SystemChoice {

   private static final String THIS_PC = "Software\\Classes\\CLSID\\{52205fd8-5dfb-447d-801a-d0b52f2e83e1}";
   private static final String SHELL = THIS_PC + "\\shell";
   private static final String VERB = SHELL + "\\opennewwindow";
   private static final String COMMAND = VERB + "\\command";

   private final Path launcher;

   ExplorerKey(Path launcher) {
      this.launcher = launcher;
   }

   @Override
   public String name() {
      return "Open with Win+E";
   }

   @Override
   public String explanation() {
      return "Win+E opens Mandorla Commander in place of File Explorer";
   }

   /// Only when it opens this very copy: another file manager may have taken the key since.
   @Override
   public boolean isOn() throws IOException {
      return WindowsRegistry.read(COMMAND, null).flatMap(ExplorerKey::program).filter(launcher::equals).isPresent();
   }

   @Override
   public void set(boolean on) throws IOException {
      if (on) {
         WindowsRegistry.write(COMMAND, null, "\"" + launcher + "\"");
         // Empty, or Windows would still open Explorer.
         WindowsRegistry.write(COMMAND, "DelegateExecute", "");
      } else if (isOn()) {
         WindowsRegistry.removeTree(VERB);
         // The keys of "This PC" itself are elsewhere.
         WindowsRegistry.removeIfEmpty(SHELL);
         WindowsRegistry.removeIfEmpty(THIS_PC);
      }
   }

   /// The program that a command line starts, with or without quotes.
   static Optional<Path> program(String command) {
      String line = command.strip();
      String program;
      if (line.startsWith("\"")) program = line.substring(1, Math.max(1, line.indexOf('"', 1)));
      else program = line.split(" ", 2)[0];
      try {
         return program.isEmpty() ? Optional.empty() : Optional.of(Path.of(program));
      } catch (InvalidPathException _) {
         return Optional.empty();
      }
   }
}
