package com.devlambda.mandorla.archive;

import com.devlambda.mandorla.core.fs.ArchiveFormat;
import com.devlambda.mandorla.core.fs.Archives;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Arrays;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.atomic.AtomicInteger;

/// Zip, 7z and tar archives, read with Apache Commons Compress. Each archive file has one file system for as long
/// as this lives. Copies go to a temporary folder, which `close` deletes: archives that are not on this computer's
/// disks, tars that were compressed, and files taken out to be opened by their programs.
public final class CompressArchives implements Archives, AutoCloseable {

   private static final byte[] ZIP = {'P', 'K', 3, 4};
   private static final byte[] EMPTY_ZIP = {'P', 'K', 5, 6};
   private static final byte[] SEVEN_Z = {'7', 'z', (byte) 0xBC, (byte) 0xAF, 0x27, 0x1C};
   private static final byte[] GZIP = {0x1F, (byte) 0x8B};
   private static final byte[] BZIP2 = {'B', 'Z', 'h'};
   private static final byte[] XZ = {(byte) 0xFD, '7', 'z', 'X', 'Z', 0};
   private static final byte[] TAR = {'u', 's', 't', 'a', 'r'};
   private static final int TAR_MAGIC_AT = 257;

   private final Map<Path, ArchiveFileSystem> open = new ConcurrentHashMap<>();
   private final AtomicInteger made = new AtomicInteger();
   private final ScheduledExecutorService timer = Executors.newSingleThreadScheduledExecutor(Thread.ofPlatform()
         .daemon().name("archive-closer").factory());
   private Path work;

   @Override
   public boolean opens(Path file) {
      return file.getFileName() != null && ArchiveFormat.of(file.getFileName().toString()).isPresent();
   }

   /// A file whose name says nothing is known by its first bytes: a .jar, .docx or .epub is a zip.
   @Override
   public Path open(Path file) throws IOException {
      try {
         ArchiveFileSystem files = open.computeIfAbsent(file, this::create);
         try {
            files.index();
         } catch (IOException | RuntimeException e) {
            open.remove(file, files);
            files.closeAll();
            throw e;
         }
         return files.getPath("/");
      } catch (UncheckedIOException e) {
         throw e.getCause();
      }
   }

   @Override
   public Path extract(Path inside) throws IOException {
      if (!(inside.getFileSystem() instanceof ArchiveFileSystem)) throw new IOException(inside + " is in no archive");
      Path folder = Files.createDirectories(work().resolve("open").resolve("" + made.incrementAndGet()));
      Path copy = Files.copy(inside, folder.resolve(inside.getFileName().toString()));
      Files.setLastModifiedTime(copy, Files.getLastModifiedTime(inside));
      return copy;
   }

   @Override
   public void close() {
      timer.shutdownNow();
      open.values().forEach(ArchiveFileSystem::closeAll);
      if (work != null) delete(work);
   }

   private ArchiveFileSystem create(Path file) {
      try {
         ArchiveFormat format = ArchiveFormat.of(file.getFileName().toString()).or(() -> sniff(file))
               .orElseThrow(() -> new IOException("This is not an archive the app can open"));
         Path folder = Files.createDirectories(work().resolve("" + made.incrementAndGet()));
         return new ArchiveFileSystem(file, format, folder, timer);
      } catch (IOException e) {
         throw new UncheckedIOException(e);
      }
   }

   private static Optional<ArchiveFormat> sniff(Path file) {
      byte[] start;
      try (InputStream in = Files.newInputStream(file)) {
         start = in.readNBytes(TAR_MAGIC_AT + TAR.length);
      } catch (IOException e) {
         return Optional.empty();
      }
      if (begins(start, 0, ZIP) || begins(start, 0, EMPTY_ZIP)) return Optional.of(ArchiveFormat.ZIP);
      if (begins(start, 0, SEVEN_Z)) return Optional.of(ArchiveFormat.SEVEN_Z);
      if (begins(start, 0, GZIP)) return Optional.of(ArchiveFormat.TAR_GZ);
      if (begins(start, 0, BZIP2)) return Optional.of(ArchiveFormat.TAR_BZ2);
      if (begins(start, 0, XZ)) return Optional.of(ArchiveFormat.TAR_XZ);
      if (begins(start, TAR_MAGIC_AT, TAR)) return Optional.of(ArchiveFormat.TAR);
      return Optional.empty();
   }

   private static boolean begins(byte[] bytes, int at, byte[] magic) {
      return bytes.length >= at + magic.length && Arrays.equals(bytes, at, at + magic.length, magic, 0, magic.length);
   }

   private synchronized Path work() throws IOException {
      if (work == null) work = Files.createTempDirectory("mandorla-archives");
      return work;
   }

   /// What cannot be deleted now, as a file still open, is left to the system's cleaning of temporary files.
   private static void delete(Path folder) {
      try {
         Files.walkFileTree(folder, new SimpleFileVisitor<>() {

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) {
               quietly(file);
               return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult postVisitDirectory(Path directory, IOException failure) {
               quietly(directory);
               return FileVisitResult.CONTINUE;
            }
         });
      } catch (IOException _) {
         return;
      }
   }

   private static void quietly(Path path) {
      try {
         Files.deleteIfExists(path);
      } catch (IOException _) {
         return;
      }
   }
}
