package com.devlambda.mandorla.archive;

import com.devlambda.mandorla.archive.ArchiveIndex.Node;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.nio.ByteBuffer;
import java.nio.channels.Channels;
import java.nio.channels.NonWritableChannelException;
import java.nio.channels.ReadableByteChannel;
import java.nio.channels.SeekableByteChannel;
import java.nio.file.AccessDeniedException;
import java.nio.file.AccessMode;
import java.nio.file.CopyOption;
import java.nio.file.DirectoryStream;
import java.nio.file.DirectoryStream.Filter;
import java.nio.file.FileStore;
import java.nio.file.FileSystem;
import java.nio.file.FileSystemException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.NotDirectoryException;
import java.nio.file.NotLinkException;
import java.nio.file.OpenOption;
import java.nio.file.Path;
import java.nio.file.ReadOnlyFileSystemException;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.BasicFileAttributeView;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.FileAttribute;
import java.nio.file.attribute.FileAttributeView;
import java.nio.file.attribute.FileTime;
import java.nio.file.spi.FileSystemProvider;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/// File operations in archives: reading only. One for all of them, as `Files.isSameFile` and others first compare
/// the providers.
final class ArchiveProvider extends FileSystemProvider {

   static final ArchiveProvider INSTANCE = new ArchiveProvider();

   private static final Set<OpenOption> WRITING = Set.of(StandardOpenOption.WRITE, StandardOpenOption.APPEND,
         StandardOpenOption.CREATE, StandardOpenOption.CREATE_NEW, StandardOpenOption.TRUNCATE_EXISTING,
         StandardOpenOption.DELETE_ON_CLOSE);

   private ArchiveProvider() {
   }

   @Override
   public String getScheme() {
      return "archive";
   }

   @Override
   public FileSystem newFileSystem(URI uri, Map<String, ?> options) {
      throw new UnsupportedOperationException();
   }

   @Override
   public FileSystem getFileSystem(URI uri) {
      throw new UnsupportedOperationException();
   }

   @Override
   public Path getPath(URI uri) {
      throw new UnsupportedOperationException();
   }

   /// Moves forward by reading; back, by reading again from the start. Enough for `Files.readAllBytes`.
   @Override
   public SeekableByteChannel newByteChannel(Path path, Set<? extends OpenOption> options,
         FileAttribute<?>... attributes) throws IOException {
      refuseWriting(options);
      Node file = file(path);
      return new ReadChannel(path, file.size);
   }

   @Override
   public InputStream newInputStream(Path path, OpenOption... options) throws IOException {
      refuseWriting(Set.of(options));
      return own(path).getFileSystem().read(file(path));
   }

   @Override
   public OutputStream newOutputStream(Path path, OpenOption... options) {
      throw new ReadOnlyFileSystemException();
   }

   @Override
   public DirectoryStream<Path> newDirectoryStream(Path directory, Filter<? super Path> filter) throws IOException {
      Node folder = node(directory, true);
      if (!folder.directory) throw new NotDirectoryException(directory.toString());
      List<Path> paths = new ArrayList<>();
      for (Node child : folder.children()) {
         Path path = directory.resolve(child.name);
         if (filter.accept(path)) paths.add(path);
      }
      return new DirectoryStream<>() {

         @Override
         public Iterator<Path> iterator() {
            return paths.iterator();
         }

         @Override
         public void close() {
            paths.clear();
         }
      };
   }

   @Override
   public void createDirectory(Path directory, FileAttribute<?>... attributes) {
      throw new ReadOnlyFileSystemException();
   }

   @Override
   public void createSymbolicLink(Path link, Path target, FileAttribute<?>... attributes) {
      throw new ReadOnlyFileSystemException();
   }

   @Override
   public void createLink(Path link, Path existing) {
      throw new ReadOnlyFileSystemException();
   }

   @Override
   public Path readSymbolicLink(Path link) throws IOException {
      Node node = node(link, false);
      if (node.target == null) throw new NotLinkException(link.toString());
      return link.getFileSystem().getPath(node.target);
   }

   @Override
   public void delete(Path path) {
      throw new ReadOnlyFileSystemException();
   }

   @Override
   public void copy(Path source, Path target, CopyOption... options) {
      throw new ReadOnlyFileSystemException();
   }

   @Override
   public void move(Path source, Path target, CopyOption... options) {
      throw new ReadOnlyFileSystemException();
   }

   @Override
   public boolean isSameFile(Path path, Path other) throws IOException {
      if (path.equals(other)) return true;
      return other instanceof ArchivePath that && that.getFileSystem() == own(path).getFileSystem()
            && path.toRealPath().equals(other.toRealPath());
   }

   @Override
   public boolean isHidden(Path path) {
      return path.getFileName() != null && path.getFileName().toString().startsWith(".");
   }

   @Override
   public FileStore getFileStore(Path path) {
      throw new UnsupportedOperationException();
   }

   @Override
   public void checkAccess(Path path, AccessMode... modes) throws IOException {
      node(path, true);
      if (List.of(modes).contains(AccessMode.WRITE)) throw new AccessDeniedException(path.toString());
   }

   @Override
   public <V extends FileAttributeView> V getFileAttributeView(Path path, Class<V> type, LinkOption... options) {
      return type == BasicFileAttributeView.class ? type.cast(new View(path, follows(options))) : null;
   }

   @Override
   public <A extends BasicFileAttributes> A readAttributes(Path path, Class<A> type, LinkOption... options)
         throws IOException {
      if (type != BasicFileAttributes.class) throw new UnsupportedOperationException(type.getName());
      return type.cast(new Attributes(node(path, follows(options))));
   }

   @Override
   public Map<String, Object> readAttributes(Path path, String names, LinkOption... options) throws IOException {
      String wanted = names.startsWith("basic:") ? names.substring("basic:".length()) : names;
      if (wanted.contains(":")) throw new UnsupportedOperationException(names);
      Attributes attributes = new Attributes(node(path, follows(options)));
      Map<String, Object> all = Map.of("lastModifiedTime", attributes.lastModifiedTime(),
            "lastAccessTime", attributes.lastAccessTime(), "creationTime", attributes.creationTime(),
            "size", attributes.size(), "isRegularFile", attributes.isRegularFile(),
            "isDirectory", attributes.isDirectory(), "isSymbolicLink", attributes.isSymbolicLink(),
            "isOther", false);
      if ("*".equals(wanted)) return all;
      Map<String, Object> some = new HashMap<>();
      for (String name : wanted.split(",")) {
         if (all.containsKey(name)) some.put(name, all.get(name));
      }
      return some;
   }

   @Override
   public void setAttribute(Path path, String name, Object value, LinkOption... options) {
      throw new ReadOnlyFileSystemException();
   }

   private static void refuseWriting(Set<? extends OpenOption> options) {
      for (OpenOption option : options) {
         if (WRITING.contains(option)) throw new ReadOnlyFileSystemException();
      }
   }

   private static Node node(Path path, boolean follow) throws IOException {
      Node node = own(path).getFileSystem().node(own(path), follow);
      if (node == null) throw new NoSuchFileException(path.toString());
      return node;
   }

   private static Node file(Path path) throws IOException {
      Node node = node(path, true);
      if (node.directory) throw new FileSystemException(path.toString(), null, "Is a folder");
      return node;
   }

   private static ArchivePath own(Path path) {
      return (ArchivePath) path;
   }

   private static boolean follows(LinkOption... options) {
      return !List.of(options).contains(LinkOption.NOFOLLOW_LINKS);
   }

   /// The times of the entry, which archives keep one of.
   private record Attributes(Node node) implements BasicFileAttributes {

      @Override
      public FileTime lastModifiedTime() {
         return FileTime.from(node.modified);
      }

      @Override
      public FileTime lastAccessTime() {
         return lastModifiedTime();
      }

      @Override
      public FileTime creationTime() {
         return lastModifiedTime();
      }

      @Override
      public boolean isRegularFile() {
         return !node.directory && node.target == null;
      }

      @Override
      public boolean isDirectory() {
         return node.directory;
      }

      @Override
      public boolean isSymbolicLink() {
         return node.target != null;
      }

      @Override
      public boolean isOther() {
         return false;
      }

      @Override
      public long size() {
         return node.size;
      }

      @Override
      public Object fileKey() {
         return null;
      }
   }

   private record View(Path path, boolean follow) implements BasicFileAttributeView {

      @Override
      public String name() {
         return "basic";
      }

      @Override
      public BasicFileAttributes readAttributes() throws IOException {
         return new Attributes(node(path, follow));
      }

      @Override
      public void setTimes(FileTime modified, FileTime accessed, FileTime created) {
         throw new ReadOnlyFileSystemException();
      }
   }

   private static final class ReadChannel implements SeekableByteChannel {

      private final Path path;
      private final long size;
      private InputStream in;
      private ReadableByteChannel channel;
      private long position;
      private boolean open = true;

      ReadChannel(Path path, long size) throws IOException {
         this.path = path;
         this.size = size;
         start();
      }

      private void start() throws IOException {
         in = Files.newInputStream(path);
         channel = Channels.newChannel(in);
         position = 0;
      }

      @Override
      public int read(ByteBuffer buffer) throws IOException {
         int read = channel.read(buffer);
         if (read > 0) position += read;
         return read;
      }

      @Override
      public int write(ByteBuffer buffer) {
         throw new NonWritableChannelException();
      }

      @Override
      public long position() {
         return position;
      }

      @Override
      public SeekableByteChannel position(long wanted) throws IOException {
         if (wanted < position) {
            in.close();
            start();
         }
         in.skipNBytes(Math.min(wanted, size) - position);
         position = wanted;
         return this;
      }

      @Override
      public long size() {
         return size;
      }

      @Override
      public SeekableByteChannel truncate(long length) {
         throw new NonWritableChannelException();
      }

      @Override
      public boolean isOpen() {
         return open;
      }

      @Override
      public void close() throws IOException {
         open = false;
         in.close();
      }
   }
}
