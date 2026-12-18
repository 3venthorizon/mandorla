package com.devlambda.mandorla.core.properties;

import com.devlambda.mandorla.core.fs.FileEntry;

import java.io.IOException;
import java.util.List;

/// Reads what the Properties pane shows. Called off the UI thread, as a server may be slow to answer.
public interface PropertyReader {

   FileProperties read(FileEntry entry) throws IOException;

   Summary summarize(List<FileEntry> entries) throws IOException;
}
