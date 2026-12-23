package com.devlambda.mandorla.archive;

import com.devlambda.mandorla.archive.ArchiveIndex.Node;
import com.devlambda.mandorla.core.fs.ArchiveFormat;
import com.devlambda.mandorla.core.fs.FileSource;
import com.devlambda.mandorla.core.fs.SourcedFileSystem;
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream;
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream;
import org.apache.commons.compress.compressors.xz.XZCompressorInputStream;

import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.FileStore;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.PathMatcher;
import java.nio.file.StandardCopyOption;
import java.nio.file.WatchService;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.FileTime;
import java.nio.file.attribute.UserPrincipalLookupService;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

/// The files of one archive, read only. It lives as long as the app, so paths in the history stay valid; it reads
/// the archive again when that has changed.
///
/// The archive is opened when something is read and closed again a moment after, so that it is not kept locked.
/// One reader is shared, as reading the entries of a 7z or tar one after the other is much faster with one; a
/// stream opened while another is open gets a reader of its own.
final class ArchiveFileSystem extends FileSystem implements SourcedFileSystem {

   private static final long IDLE_SECONDS = 3;

   private final Path container;
   private final ArchiveFormat format;
   private final Path work;
   private final ScheduledExecutorService timer;
   private final ArchiveFileSource source = new ArchiveFileSource(this);
   private final Semaphore sharing = new Semaphore(1);

   private Stamp stamp;
   private ArchiveIndex index;
   /// The archive on this computer's disks, or a copy of it, decompressed for a tar that was compressed.
   private Path content;
   private int generation;
   private Reader shared;
   private int sharedGeneration;
   private ScheduledFuture<?> closing;

   /// `work`: a folder of its own for copies.
   ArchiveFileSystem(Path container, ArchiveFormat format, Path work, ScheduledExecutorService timer) {
      this.container = container;
      this.format = format;
      this.work = work;
      this.timer = timer;
   }

   Path container() {
      return container;
   }

   /// That of the computer or server the outermost archive is on.
   String outerSeparator() {
      FileSystem holder = container.getFileSystem();
      return holder instanceof ArchiveFileSystem outer ? outer.outerSeparator() : holder.getSeparator();
   }

   boolean backslashes() {
      return "\\".equals(outerSeparator());
   }

   /// The node of an absolute path, or null.
   Node node(ArchivePath path, boolean follow) throws IOException {
      List<String> names = ArchiveIndex.names(String.join("/", ((ArchivePath) path.toAbsolutePath()).names()));
      return names == null ? null : index().find(names, follow);
   }

   synchronized ArchiveIndex index() throws IOException {
      Stamp now = Stamp.of(container);
      if (!now.equals(stamp)) load(now);
      return index;
   }

   InputStream read(Node node) throws IOException {
      if (!sharing.tryAcquire()) {
         Reader own = Reader.open(content(), format);
         return new Release(open(own, node), own::close);
      }
      try {
         Reader reader = shared();
         return new Release(open(reader, node), this::release);
      } catch (IOException | RuntimeException e) {
         release();
         throw e;
      }
   }

   private static InputStream open(Reader reader, Node node) throws IOException {
      try {
         return reader.open(node.ordinal);
      } catch (IOException | RuntimeException e) {
         reader.close();
         throw e;
      }
   }

   private synchronized Path content() {
      return content;
   }

   private synchronized Reader shared() throws IOException {
      if (closing != null) closing.cancel(false);
      if (shared != null && sharedGeneration != generation) closeShared();
      if (shared == null) {
         shared = Reader.open(content, format);
         sharedGeneration = generation;
      }
      return shared;
   }

   private synchronized void release() {
      sharing.release();
      closing = timer.schedule(this::closeIdle, IDLE_SECONDS, TimeUnit.SECONDS);
   }

   private void closeIdle() {
      if (!sharing.tryAcquire()) return;
      try {
         synchronized (this) {
            closeShared();
         }
      } finally {
         sharing.release();
      }
   }

   private void closeShared() {
      try {
         if (shared != null) shared.close();
      } catch (IOException _) {
         // Only read from: nothing is lost.
      }
      shared = null;
   }

   /// Files of an earlier generation may still be read from; they go with the work folder.
   private void load(Stamp now) throws IOException {
      generation++;
      Path local = container;
      if (container.getFileSystem() != FileSystems.getDefault()) {
         local = work.resolve(generation + "-" + container.getFileName());
         Files.copy(container, local, StandardCopyOption.REPLACE_EXISTING);
      }
      Path read = decompressed(local);
      try (Reader reader = Reader.open(read, format)) {
         index = new ArchiveIndex(reader.items(), format == ArchiveFormat.ZIP || format == ArchiveFormat.SEVEN_Z);
      }
      content = read;
      stamp = now;
   }

   private Path decompressed(Path file) throws IOException {
      if (format == ArchiveFormat.ZIP || format == ArchiveFormat.SEVEN_Z || format == ArchiveFormat.TAR) return file;
      Path tar = work.resolve(generation + ".tar");
      try (InputStream in = Files.newInputStream(file); InputStream plain = decompress(in)) {
         Files.copy(plain, tar, StandardCopyOption.REPLACE_EXISTING);
      }
      return tar;
   }

   private InputStream decompress(InputStream in) throws IOException {
      return switch (format) {
         case TAR_GZ -> GzipCompressorInputStream.builder().setInputStream(in).setDecompressConcatenated(true).get();
         case TAR_BZ2 -> new BZip2CompressorInputStream(in, true);
         case TAR_XZ -> new XZCompressorInputStream(in, true);
         default -> throw new IllegalStateException(format.toString());
      };
   }

   synchronized void closeAll() {
      if (closing != null) closing.cancel(false);
      closeShared();
   }

   @Override
   public FileSource source() {
      return source;
   }

   @Override
   public ArchiveProvider provider() {
      return ArchiveProvider.INSTANCE;
   }

   /// Never closed: it lives as long as the app.
   @Override
   public void close() {
      return;
   }

   @Override
   public boolean isOpen() {
      return true;
   }

   @Override
   public boolean isReadOnly() {
      return true;
   }

   @Override
   public String getSeparator() {
      return "/";
   }

   @Override
   public Iterable<Path> getRootDirectories() {
      return List.of(getPath("/"));
   }

   @Override
   public Iterable<FileStore> getFileStores() {
      return List.of();
   }

   @Override
   public Set<String> supportedFileAttributeViews() {
      return Set.of("basic");
   }

   @Override
   public Path getPath(String first, String... more) {
      StringBuilder text = new StringBuilder(first);
      for (String part : more) {
         text.append(text.isEmpty() || part.isEmpty() ? "" : "/").append(part);
      }
      return new ArchivePath(this, text.toString());
   }

   @Override
   public PathMatcher getPathMatcher(String pattern) {
      throw new UnsupportedOperationException();
   }

   @Override
   public UserPrincipalLookupService getUserPrincipalLookupService() {
      throw new UnsupportedOperationException();
   }

   @Override
   public WatchService newWatchService() {
      throw new UnsupportedOperationException();
   }

   /// When the archive was last changed, as far as can be told without reading it.
   private record Stamp(long size, FileTime modified) {

      static Stamp of(Path file) throws IOException {
         BasicFileAttributes attributes = Files.readAttributes(file, BasicFileAttributes.class);
         return new Stamp(attributes.size(), attributes.lastModifiedTime());
      }
   }

   /// Runs `done` once, when the stream is closed.
   private static final class Release extends FilterInputStream {

      private final Closer done;
      private boolean closed;

      Release(InputStream in, Closer done) {
         super(in);
         this.done = done;
      }

      @Override
      public void close() throws IOException {
         if (closed) return;
         closed = true;
         try {
            super.close();
         } finally {
            done.close();
         }
      }
   }

   @FunctionalInterface
   private interface Closer {

      void close() throws IOException;
   }
}
