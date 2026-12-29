package com.devlambda.mandorla.app;

import com.devlambda.mandorla.core.settings.SystemChoice;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

/// Makes Windows open folders and drives with `launcher`, by an `open` of their own in the user's part of the
/// registry. Only `Directory` and `Drive` get one, not `Folder`, which would also take the Control Panel, the Recycle
/// Bin and others that have no path.
///
/// Only for the installed app: were the program gone and this left behind, no folder would open any more.
/// `packaging/installer.wxi` removes the same values when uninstalling, and follows the app to another folder.
final class ExplorerFolders implements SystemChoice {

   static final String CLASSES = "Software\\Classes";
   private static final String VERB = "open";

   private final Path launcher;
   private final List<Kind> kinds;

   private record Kind(String key, String argument) {

      private String shell() {
         return key + "\\shell";
      }

      private String verb() {
         return shell() + "\\" + VERB;
      }

      private String command() {
         return verb() + "\\command";
      }
   }

   ExplorerFolders(Path launcher, String classes) {
      this.launcher = launcher;
      // A drive is `C:\`, whose backslash would escape a quote after it.
      kinds = List.of(new Kind(classes + "\\Directory", "\"%1\""), new Kind(classes + "\\Drive", "%1"));
   }

   @Override
   public String name() {
      return "Open folders and drives";
   }

   @Override
   public String explanation() {
      return "Folders and drives opened from the desktop, File Explorer or other programs open in Mandorla Commander";
   }

   @Override
   public boolean isOn() throws IOException {
      for (Kind kind : kinds) {
         if (!isOurs(kind) || !isDefault(kind)) return false;
      }
      return true;
   }

   @Override
   public void set(boolean on) throws IOException {
      for (Kind kind : kinds) {
         if (on) switchOn(kind);
         else if (isOurs(kind)) switchOff(kind);
      }
      WindowsShell.associationsChanged();
   }

   private void switchOn(Kind kind) throws IOException {
      WindowsRegistry.write(kind.command(), null, "\"" + launcher + "\" " + kind.argument());
      // Windows itself says "none" here, which would leave a double-click to Explorer.
      WindowsRegistry.write(kind.shell(), null, VERB);
   }

   private static void switchOff(Kind kind) throws IOException {
      if (isDefault(kind)) WindowsRegistry.removeValue(kind.shell(), null);
      WindowsRegistry.removeTree(kind.verb());
      WindowsRegistry.removeIfEmpty(kind.shell());
      WindowsRegistry.removeIfEmpty(kind.key());
   }

   /// Another file manager may have taken it since.
   private boolean isOurs(Kind kind) throws IOException {
      Optional<String> command = WindowsRegistry.read(kind.command(), null);
      return command.flatMap(ExplorerKey::program).filter(launcher::equals).isPresent();
   }

   private static boolean isDefault(Kind kind) throws IOException {
      return WindowsRegistry.read(kind.shell(), null).filter(VERB::equalsIgnoreCase).isPresent();
   }
}
