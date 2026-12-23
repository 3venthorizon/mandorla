package com.devlambda.mandorla.core.fs;

/// A file system that brings the source of its entries, such as an archive, so that `FileSources` finds it without
/// being told of each one.
public interface SourcedFileSystem {

   FileSource source();
}
