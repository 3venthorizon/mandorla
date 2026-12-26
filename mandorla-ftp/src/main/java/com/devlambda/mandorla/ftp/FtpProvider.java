package com.devlambda.mandorla.ftp;

import com.devlambda.mandorla.core.fs.UnixAttributes;
import com.devlambda.mandorla.ftp.Entry.Kind;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.nio.channels.SeekableByteChannel;
import java.nio.file.AccessMode;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.CopyOption;
import java.nio.file.DirectoryStream;
import java.nio.file.DirectoryStream.Filter;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.FileStore;
import java.nio.file.FileSystem;
import java.nio.file.FileSystemException;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.NotLinkException;
import java.nio.file.OpenOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.BasicFileAttributeView;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.FileAttribute;
import java.nio.file.attribute.FileAttributeView;
import java.nio.file.attribute.PosixFileAttributeView;
import java.nio.file.attribute.PosixFileAttributes;
import java.nio.file.spi.FileSystemProvider;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.LongConsumer;

/// File operations on servers. One for all of them, as `Files.isSameFile` and others first compare the providers.
final class FtpProvider extends FileSystemProvider {

   static final FtpProvider INSTANCE = new FtpProvider();

   private static final String UNIX = "unix:";
   private static final int MODIFIED = 213;
   private static final int SPECIAL = 07000;
   private static final DateTimeFormatter TIME =
         DateTimeFormatter.ofPattern("yyyyMMddHHmmss").withZone(ZoneOffset.UTC);

   private FtpProvider() {
   }

   @Override
   public String getScheme() {
      return "ftp";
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

   @Override
   public SeekableByteChannel newByteChannel(Path path, Set<? extends OpenOption> options,
         FileAttribute<?>... attributes) {
      throw new UnsupportedOperationException();
   }

   @Override
   public InputStream newInputStream(Path path, OpenOption... options) throws IOException {
      return of(path).connection().read(path);
   }

   @Override
   public OutputStream newOutputStream(Path path, OpenOption... options) throws IOException {
      Set<OpenOption> wanted = Set.of(options);
      if (wanted.contains(StandardOpenOption.CREATE_NEW) && exists(path)) {
         throw new FileAlreadyExistsException(path.toString());
      }
      FtpFileSystem files = of(path);
      // An upload that breaks off may leave a part.
      files.outdated(path);
      boolean append = wanted.contains(StandardOpenOption.APPEND);
      LongConsumer stored = append ? s -> files.outdated(path) : s -> files.arrived(path, s);
      return files.connection().write(path, append, stored);
   }

   @Override
   public DirectoryStream<Path> newDirectoryStream(Path directory, Filter<? super Path> filter) throws IOException {
      List<Path> paths = new ArrayList<>();
      for (Entry entry : of(directory).entries(directory)) {
         Path path = directory.resolve(entry.name());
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
   public void createDirectory(Path directory, FileAttribute<?>... attributes) throws IOException {
      try {
         run(directory, client -> client.makeDirectory(directory.toString()));
      } catch (FileSystemException e) {
         throw exists(directory) ? new FileAlreadyExistsException(directory.toString()) : e;
      }
      of(directory).outdated(directory);
   }

   @Override
   public void createSymbolicLink(Path link, Path target, FileAttribute<?>... attributes) throws IOException {
      throw new RefusedException(link.toString(), "FTP cannot create links");
   }

   @Override
   public Path readSymbolicLink(Path link) throws IOException {
      Entry entry = of(link).entry(link);
      if (entry.kind() != Kind.LINK) throw new NotLinkException(link.toString());
      return of(link).getPath(entry.link().orElseThrow(
            () -> new RefusedException(link.toString(), "The server does not tell where the link leads")));
   }

   @Override
   public void delete(Path path) throws IOException {
      Kind kind = of(path).entry(path).kind();
      switch (kind) {
         case FOLDER -> run(path, client -> client.removeDirectory(path.toString()));
         case FOLDER_OR_LINK -> run(path, client -> client.deleteFile(path.toString())
               || client.removeDirectory(path.toString()));
         default -> run(path, client -> client.deleteFile(path.toString()));
      }
      of(path).changed(path, null);
   }

   /// Links only: the contents of files are copied by `Transfer`, which shows the progress.
   @Override
   public void copy(Path source, Path target, CopyOption... options) throws IOException {
      if (!List.of(options).contains(LinkOption.NOFOLLOW_LINKS) || !read(source, false).isSymbolicLink()) {
         throw new UnsupportedOperationException();
      }
      createSymbolicLink(target, source);
   }

   /// Fails as "not atomic" if the server cannot do it in one step, so that the caller copies instead.
   @Override
   public void move(Path source, Path target, CopyOption... options) throws IOException {
      if (of(source) != of(target)) {
         throw new AtomicMoveNotSupportedException(source.toString(), target.toString(), "Not on the same server");
      }
      if (source.equals(target)) return;
      Entry moved = of(source).entry(source);
      boolean atomic = List.of(options).contains(StandardCopyOption.ATOMIC_MOVE);
      boolean replace = atomic || List.of(options).contains(StandardCopyOption.REPLACE_EXISTING);
      if (!replace && exists(target)) throw new FileAlreadyExistsException(target.toString());
      try {
         rename(source, target);
      } catch (FileSystemException e) {
         if (atomic) {
            throw new AtomicMoveNotSupportedException(source.toString(), target.toString(), e.getReason());
         }
         // Some servers do not replace anything.
         if (!replace || !exists(target)) throw e;
         delete(target);
         rename(source, target);
      }
      of(source).changed(source, null);
      of(target).changed(target, moved.named(target.getFileName().toString()));
   }

   private static void rename(Path source, Path target) throws IOException {
      run(source, client -> client.rename(source.toString(), target.toString()));
   }

   /// Two accounts on a server may each see folders of their own under the same path, or the same ones. To be taken
   /// for one file, everything the server tells about it has to be the same too.
   @Override
   public boolean isSameFile(Path path, Path other) throws IOException {
      if (path.equals(other)) return true;
      if (!(other.getFileSystem() instanceof FtpFileSystem files)) return false;
      if (!files.server().host().equals(of(path).server().host())) return false;
      Path real = path.toRealPath();
      Path otherReal = other.toRealPath();
      if (!real.toString().equals(otherReal.toString())) return false;
      return files == of(path) || files.entry(otherReal).equals(of(path).entry(real));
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
      read(path, true);
   }

   @Override
   public <V extends FileAttributeView> V getFileAttributeView(Path path, Class<V> type, LinkOption... options) {
      boolean posix = type == PosixFileAttributeView.class
            && path.getFileSystem().supportedFileAttributeViews().contains("posix");
      if (!posix && type != BasicFileAttributeView.class) return null;
      return type.cast(new FtpAttributeView(path, follows(options)));
   }

   @Override
   public <A extends BasicFileAttributes> A readAttributes(Path path, Class<A> type, LinkOption... options)
         throws IOException {
      if (type != BasicFileAttributes.class && type != PosixFileAttributes.class) {
         throw new UnsupportedOperationException();
      }
      return type.cast(read(path, follows(options)));
   }

   /// What `NioAttributeEditor` asks for.
   @Override
   public Map<String, Object> readAttributes(Path path, String names, LinkOption... options) throws IOException {
      if (!(UNIX + "mode,owner,group").equals(names)) throw new UnsupportedOperationException(names);
      if (of(path).entry(path).unix().isEmpty()) of(path).outdated(path);
      UnixAttributes unix = of(path).entry(path).unix().orElseThrow(
            () -> new RefusedException(path.toString(), "The server does not tell the permissions"));
      return Map.of("mode", unix.mode(), "owner", new FtpAttributes.Account(unix.owner()),
            "group", new FtpAttributes.Account(unix.group()));
   }

   @Override
   public void setAttribute(Path path, String name, Object value, LinkOption... options) throws IOException {
      if (!(UNIX + "mode").equals(name)) throw new UnsupportedOperationException(name);
      setMode(path, (int) value);
   }

   static void setMode(Path path, int mode) throws IOException {
      run(path, client -> client.sendSiteCommand("CHMOD " + UnixAttributes.octal(mode) + " " + path));
      of(path).outdated(path);
      // vsftpd leaves these out and does not say so.
      boolean special = (mode & SPECIAL) != 0;
      if (special && of(path).entry(path).unix().map(UnixAttributes::mode).orElse(mode) != mode) {
         throw new RefusedException(path.toString(), "The server only sets the permissions to read, write and run");
      }
   }

   static void setModified(Path path, Instant time) throws IOException {
      String text = TIME.format(time);
      Entry before = of(path).entry(path);
      run(path, client -> setModified(client, path, text));
      of(path).changed(path, before.modified(time.truncatedTo(ChronoUnit.SECONDS)));
   }

   /// vsftpd takes a time with `MDTM`, which otherwise only tells it.
   private static boolean setModified(FtpClient client, Path path, String time) throws IOException {
      if (client.hasFeature("MFMT")) return client.setModificationTime(path.toString(), time);
      return client.hasFeature("MDTM") && client.sendCommand("MDTM", time + " " + path) == MODIFIED;
   }

   static FtpAttributes read(Path path, boolean follow) throws IOException {
      return new FtpAttributes(path, follow ? of(path).followed(path) : of(path).entry(path));
   }

   static FtpFileSystem of(Path path) {
      return ((FtpPath) path).getFileSystem();
   }

   private static boolean exists(Path path) throws IOException {
      try {
         read(path, false);
         return true;
      } catch (NoSuchFileException e) {
         return false;
      }
   }

   private static boolean follows(LinkOption... options) {
      return options.length == 0;
   }

   private static void run(Path path, Action action) throws IOException {
      of(path).connection().request(path, client -> perform(client, path, action));
   }

   private static Void perform(FtpClient client, Path path, Action action) throws IOException {
      if (!action.accepted(client)) throw FtpConnection.refusal(client, path);
      return null;
   }

   @FunctionalInterface
   private interface Action {

      boolean accepted(FtpClient client) throws IOException;
   }
}
