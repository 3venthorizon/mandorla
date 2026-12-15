package com.devlambda.mandorla.app;

import com.devlambda.mandorla.core.operation.Trash;

import java.awt.Desktop;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;

/// The operating system's trash, through AWT.
final class DesktopTrash implements Trash {

   private static final boolean WINDOWS = System.getProperty("os.name").startsWith("Windows");

   @Override
   public void moveToTrash(Path path) throws IOException {
      if (!Files.exists(path, LinkOption.NOFOLLOW_LINKS)) {
         throw new NoSuchFileException(path.toString());
      }
      if (WINDOWS) {
         RecycleBin.requireRoomFor(path);
      }
      if (!Desktop.isDesktopSupported() || !Desktop.getDesktop().isSupported(Desktop.Action.MOVE_TO_TRASH)) {
         throw new IOException("No trash available on this system");
      }
      if (!Desktop.getDesktop().moveToTrash(path.toFile())) {
         throw new IOException("Could not be moved to the Recycle Bin, or is in use by another program");
      }
   }
}
