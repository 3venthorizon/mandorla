package com.devlambda.mandorla.core.preview;

import com.devlambda.mandorla.core.fs.FileEntry;

import java.io.IOException;

@FunctionalInterface
public interface Previewer {

   /// Reads from the disk, so not to be called on the UI thread.
   Preview preview(FileEntry entry) throws IOException;
}
