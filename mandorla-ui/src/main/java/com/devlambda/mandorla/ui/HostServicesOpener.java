package com.devlambda.mandorla.ui;

import com.devlambda.mandorla.core.fs.FileOpener;
import javafx.application.HostServices;

import java.nio.file.Path;

/// Opens files with the operating system's default application.
public final class HostServicesOpener implements FileOpener {

   private final HostServices hostServices;

   public HostServicesOpener(HostServices hostServices) {
      this.hostServices = hostServices;
   }

   @Override
   public void open(Path file) {
      hostServices.showDocument(file.toUri().toString());
   }
}
