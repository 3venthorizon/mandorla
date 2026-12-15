package com.devlambda.mandorla.core.operation;

import com.devlambda.mandorla.core.fs.FileEntry;

/// `replaceable` is false when a file meets a folder: replacing would destroy the whole folder.
public record Conflict(FileEntry incoming, FileEntry existing, boolean replaceable) {
}
