package com.devlambda.mandorla.app;

import com.devlambda.mandorla.core.operation.Trash;

import java.awt.Desktop;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.Optional;

/// The operating system's trash, through AWT.
final class DesktopTrash implements Trash {

   private static final boolean WINDOWS = System.getProperty("os.name").startsWith("Windows");

   @Override
   public Optional<String> objection(Path path) {
      try {
         return WINDOWS ? RecycleBin.objection(path) : Optional.empty();
      } catch (IOException e) {
         // Not knowing is no reason to offer permanent deletion; moveToTrash will meet the problem and report it.
         return Optional.empty();
      }
   }

   @Override
   public void moveToTrash(Path path) throws IOException {
      if (!Files.exists(path, LinkOption.NOFOLLOW_LINKS)) {
         throw new NoSuchFileException(path.toString());
      }
      Optional<String> objection = WINDOWS ? RecycleBin.objection(path) : Optional.empty();
      if (objection.isPresent()) {
         throw new IOException(objection.get());
      }
      if (!Desktop.isDesktopSupported() || !Desktop.getDesktop().isSupported(Desktop.Action.MOVE_TO_TRASH)) {
         throw new IOException("No trash available on this system");
      }
      if (!Desktop.getDesktop().moveToTrash(path.toFile())) {
         throw new IOException("Could not be moved to the Recycle Bin, or is in use by another program");
      }
   }
}
