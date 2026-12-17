package com.devlambda.mandorla.sftp;

import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.ProviderMismatchException;
import java.nio.file.WatchEvent.Kind;
import java.nio.file.WatchEvent.Modifier;
import java.nio.file.WatchKey;
import java.nio.file.WatchService;
import java.util.ArrayList;
import java.util.List;

/// A Unix path on a server. Two are equal if they have the same text and are on the same server.
final class RemotePath implements Path {

   private final RemoteFileSystem files;
   /// Without a slash at the end, except for the root, and without two in a row.
   private final String text;

   RemotePath(RemoteFileSystem files, String text) {
      this.files = files;
      String single = text.replaceAll("/{2,}", "/");
      this.text = single.length() > 1 && single.endsWith("/") ? single.substring(0, single.length() - 1) : single;
   }

   @Override
   public RemoteFileSystem getFileSystem() {
      return files;
   }

   @Override
   public boolean isAbsolute() {
      return text.startsWith("/");
   }

   @Override
   public Path getRoot() {
      return isAbsolute() ? at("/") : null;
   }

   @Override
   public Path getFileName() {
      List<String> names = names();
      return names.isEmpty() ? null : at(names.getLast());
   }

   @Override
   public Path getParent() {
      int slash = text.lastIndexOf('/');
      if (slash < 0 || text.length() == 1) return null;
      return at(slash == 0 ? "/" : text.substring(0, slash));
   }

   @Override
   public int getNameCount() {
      return names().size();
   }

   @Override
   public Path getName(int index) {
      return subpath(index, index + 1);
   }

   @Override
   public Path subpath(int from, int to) {
      List<String> names = names();
      if (from < 0 || to > names.size() || from >= to) throw new IllegalArgumentException(from + ", " + to);
      return at(String.join("/", names.subList(from, to)));
   }

   @Override
   public boolean startsWith(Path other) {
      if (!(other instanceof RemotePath path) || path.files != files || path.isAbsolute() != isAbsolute()) return false;
      List<String> names = names();
      List<String> first = path.names();
      return first.size() <= names.size() && names.subList(0, first.size()).equals(first);
   }

   @Override
   public boolean endsWith(Path other) {
      if (!(other instanceof RemotePath path) || path.files != files) return false;
      if (path.isAbsolute()) return equals(path);
      List<String> names = names();
      List<String> last = path.names();
      return last.size() <= names.size() && names.subList(names.size() - last.size(), names.size()).equals(last);
   }

   @Override
   public Path normalize() {
      List<String> kept = new ArrayList<>();
      for (String name : names()) {
         boolean up = "..".equals(name);
         if (up && !kept.isEmpty() && !"..".equals(kept.getLast())) {
            kept.removeLast();
         } else if (!".".equals(name) && !(up && isAbsolute())) {
            kept.add(name);
         }
      }
      return at((isAbsolute() ? "/" : "") + String.join("/", kept));
   }

   @Override
   public Path resolve(Path other) {
      RemotePath path = own(other);
      if (path.isAbsolute() || text.isEmpty()) return path;
      return path.text.isEmpty() ? this : at(text + "/" + path.text);
   }

   @Override
   public Path relativize(Path other) {
      RemotePath path = own(other);
      if (path.isAbsolute() != isAbsolute()) throw new IllegalArgumentException("Only one of the paths is absolute");
      List<String> from = names();
      List<String> to = path.names();
      int common = 0;
      while (common < from.size() && common < to.size() && from.get(common).equals(to.get(common))) {
         common++;
      }
      List<String> names = new ArrayList<>();
      from.subList(common, from.size()).forEach(n -> names.add(".."));
      names.addAll(to.subList(common, to.size()));
      return at(String.join("/", names));
   }

   @Override
   public URI toUri() {
      try {
         return new URI("sftp", files.server().user(), files.server().host(), files.server().port(),
               toAbsolutePath().toString(), null, null);
      } catch (URISyntaxException e) {
         throw new IllegalStateException(e);
      }
   }

   @Override
   public Path toAbsolutePath() {
      return isAbsolute() ? this : at("/" + text);
   }

   @Override
   public Path toRealPath(LinkOption... options) throws IOException {
      return files.realPath(this);
   }

   @Override
   public WatchKey register(WatchService watcher, Kind<?>[] events, Modifier... modifiers) {
      throw new UnsupportedOperationException();
   }

   @Override
   public int compareTo(Path other) {
      return text.compareTo(own(other).text);
   }

   @Override
   public boolean equals(Object other) {
      return other instanceof RemotePath path && path.files == files && path.text.equals(text);
   }

   @Override
   public int hashCode() {
      return 31 * System.identityHashCode(files) + text.hashCode();
   }

   @Override
   public String toString() {
      return text;
   }

   /// The empty path has one name, which is empty, as NIO prescribes.
   private List<String> names() {
      if ("/".equals(text)) return List.of();
      return List.of((isAbsolute() ? text.substring(1) : text).split("/"));
   }

   private RemotePath at(String other) {
      return new RemotePath(files, other);
   }

   private RemotePath own(Path other) {
      if (other instanceof RemotePath path && path.files == files) return path;
      throw new ProviderMismatchException(other + " is not on " + files.server());
   }
}
