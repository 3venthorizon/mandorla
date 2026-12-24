package com.devlambda.mandorla.core.fs;

import java.io.IOException;
import java.nio.file.FileSystem;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

/// This computer, the servers that are connected, and the archives that are open. Which of them a path belongs to is
/// told by its file system.
/// `add`, `remove` and the listeners are for the UI thread.
public final class FileSources implements FileSource {

   private final FileSource local;
   private final List<Runnable> listeners = new ArrayList<>();
   private volatile Map<FileSystem, FileSource> servers = Map.of();

   public FileSources(FileSource local) {
      this.local = local;
   }

   public void add(FileSystem files, FileSource source) {
      if (!servers.containsKey(files)) {
         Map<FileSystem, FileSource> changed = new LinkedHashMap<>(servers);
         changed.put(files, source);
         change(changed);
      }
   }

   public void remove(FileSystem files) {
      if (servers.containsKey(files)) {
         Map<FileSystem, FileSource> changed = new LinkedHashMap<>(servers);
         changed.remove(files);
         change(changed);
      }
   }

   @Override
   public List<FileEntry> list(Path directory) throws IOException {
      return of(directory).list(directory);
   }

   @Override
   public List<Path> roots() {
      return Stream.concat(Stream.of(local), servers.values().stream())
            .flatMap(s -> s.roots().stream())
            .toList();
   }

   @Override
   public Optional<Space> space(Path path) {
      return of(path).space(path);
   }

   @Override
   public String rootName(Path root) {
      return of(root).rootName(root);
   }

   @Override
   public boolean remote(Path path) {
      return of(path).remote(path);
   }

   @Override
   public Optional<Path> container(Path path) {
      return of(path).container(path);
   }

   @Override
   public boolean readOnly(Path path) {
      return of(path).readOnly(path);
   }

   @Override
   public void onRootsChanged(Runnable listener) {
      listeners.add(listener);
   }

   private void change(Map<FileSystem, FileSource> changed) {
      servers = changed;
      listeners.forEach(Runnable::run);
   }

   private FileSource of(Path path) {
      FileSystem files = path.getFileSystem();
      if (files instanceof SourcedFileSystem sourced) return sourced.source();
      return servers.getOrDefault(files, local);
   }
}
