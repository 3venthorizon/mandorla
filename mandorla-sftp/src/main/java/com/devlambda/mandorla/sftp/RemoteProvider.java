package com.devlambda.mandorla.sftp;

import com.devlambda.mandorla.core.fs.UnixAttributes;
import com.devlambda.mandorla.sftp.SshConnection.Request;
import org.apache.sshd.sftp.client.SftpClient;
import org.apache.sshd.sftp.client.SftpClient.Attributes;
import org.apache.sshd.sftp.client.SftpClient.OpenMode;
import org.apache.sshd.sftp.client.extensions.openssh.OpenSSHPosixRenameExtension;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.nio.channels.SeekableByteChannel;
import java.nio.file.AccessDeniedException;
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
import java.nio.file.OpenOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.BasicFileAttributeView;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.FileAttribute;
import java.nio.file.attribute.FileAttributeView;
import java.nio.file.attribute.FileTime;
import java.nio.file.attribute.PosixFileAttributeView;
import java.nio.file.attribute.PosixFileAttributes;
import java.nio.file.spi.FileSystemProvider;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/// File operations on servers. One for all of them, as `Files.isSameFile` and others first compare the providers.
final class RemoteProvider extends FileSystemProvider {

   static final RemoteProvider INSTANCE = new RemoteProvider();

   private static final String UNIX = "unix:";

   private RemoteProvider() {
   }

   @Override
   public String getScheme() {
      return "sftp";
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
      Set<OpenOption> wanted = options.length == 0
            ? Set.of(StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING) : Set.of(options);
      Set<OpenMode> modes = EnumSet.of(OpenMode.Write);
      add(modes, wanted, StandardOpenOption.APPEND, OpenMode.Append);
      add(modes, wanted, StandardOpenOption.CREATE, OpenMode.Create);
      add(modes, wanted, StandardOpenOption.TRUNCATE_EXISTING, OpenMode.Truncate);
      if (wanted.contains(StandardOpenOption.CREATE_NEW)) modes.addAll(Set.of(OpenMode.Create, OpenMode.Exclusive));
      return of(path).connection().write(path, modes);
   }

   @Override
   public DirectoryStream<Path> newDirectoryStream(Path directory, Filter<? super Path> filter) throws IOException {
      List<Path> paths = new ArrayList<>();
      for (SftpClient.DirEntry entry : of(directory).entries(directory)) {
         Path path = directory.resolve(entry.getFilename());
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
         run(directory, sftp -> sftp.mkdir(directory.toString()));
      } catch (RefusedException e) {
         throw exists(directory) ? new FileAlreadyExistsException(directory.toString()) : e;
      }
   }

   @Override
   public void createSymbolicLink(Path link, Path target, FileAttribute<?>... attributes) throws IOException {
      try {
         run(link, sftp -> sftp.symLink(link.toString(), target.toString()));
      } catch (RefusedException e) {
         throw exists(link) ? new FileAlreadyExistsException(link.toString()) : e;
      }
   }

   @Override
   public Path readSymbolicLink(Path link) throws IOException {
      return of(link).getPath(of(link).connection().request(link, sftp -> sftp.readLink(link.toString())));
   }

   @Override
   public void delete(Path path) throws IOException {
      if (read(path, false).isDirectory()) {
         run(path, sftp -> sftp.rmdir(path.toString()));
      } else {
         run(path, sftp -> sftp.remove(path.toString()));
      }
   }

   /// Links only: the contents of files are copied by `Transfer`, which shows the progress.
   @Override
   public void copy(Path source, Path target, CopyOption... options) throws IOException {
      if (!List.of(options).contains(LinkOption.NOFOLLOW_LINKS) || !read(source, false).isSymbolicLink()) {
         throw new UnsupportedOperationException();
      }
      if (List.of(options).contains(StandardCopyOption.REPLACE_EXISTING) && exists(target)) delete(target);
      createSymbolicLink(target, readSymbolicLink(source));
   }

   /// Fails as "not atomic" if the server cannot do it in one step, so that the caller copies instead.
   @Override
   public void move(Path source, Path target, CopyOption... options) throws IOException {
      if (of(source) != of(target)) {
         throw new AtomicMoveNotSupportedException(source.toString(), target.toString(), "Not on the same server");
      }
      if (source.equals(target)) return;
      boolean atomic = List.of(options).contains(StandardCopyOption.ATOMIC_MOVE);
      boolean replace = atomic || List.of(options).contains(StandardCopyOption.REPLACE_EXISTING);
      if (!replace && exists(target)) throw new FileAlreadyExistsException(target.toString());
      try {
         if (!of(source).connection().request(source, sftp -> rename(sftp, source, target))) {
            renameInSteps(source, target, atomic);
         }
      } catch (RefusedException e) {
         throw atomic ? new AtomicMoveNotSupportedException(source.toString(), target.toString(), e.getReason()) : e;
      }
   }

   private static boolean rename(SftpClient sftp, Path source, Path target) throws IOException {
      OpenSSHPosixRenameExtension extension = sftp.getExtension(OpenSSHPosixRenameExtension.class);
      if (extension == null || !extension.isSupported()) return false;
      extension.posixRename(source.toString(), target.toString());
      return true;
   }

   /// Plain SFTP does not replace anything.
   private void renameInSteps(Path source, Path target, boolean atomic) throws IOException {
      if (exists(target)) {
         if (atomic) {
            throw new AtomicMoveNotSupportedException(source.toString(), target.toString(), "The name is taken");
         }
         delete(target);
      }
      run(source, sftp -> sftp.rename(source.toString(), target.toString()));
   }

   @Override
   public boolean isSameFile(Path path, Path other) throws IOException {
      if (path.equals(other)) return true;
      return other.getFileSystem() instanceof RemoteFileSystem files && files.isSameServer(of(path))
            && path.toRealPath().toString().equals(other.toRealPath().toString());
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
      return type == PosixFileAttributeView.class || type == BasicFileAttributeView.class
            ? type.cast(new RemoteAttributeView(path, follows(options))) : null;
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
      UnixAttributes unix = of(path).unix(path, read(path, follows(options)).raw());
      return Map.of("mode", unix.mode(), "owner", new RemoteAttributes.Account(unix.owner()),
            "group", new RemoteAttributes.Account(unix.group()));
   }

   @Override
   public void setAttribute(Path path, String name, Object value, LinkOption... options) throws IOException {
      if (!(UNIX + "mode").equals(name)) throw new UnsupportedOperationException(name);
      setMode(path, (int) value);
   }

   static void setMode(Path path, int mode) throws IOException {
      try {
         run(path, sftp -> sftp.setStat(path.toString(), new Attributes().perms(mode)));
      } catch (AccessDeniedException e) {
         // What Linux itself says, which SFTP does not tell apart from other refusals.
         throw new FileSystemException(path.toString(), null, ChangeOwner.NOT_PERMITTED);
      }
   }

   static void setModified(Path path, FileTime time) throws IOException {
      // The protocol sets both times or none.
      run(path, sftp -> sftp.setStat(path.toString(), new Attributes().modifyTime(time).accessTime(time)));
   }

   static RemoteAttributes read(Path path, boolean follow) throws IOException {
      return new RemoteAttributes(of(path).connection().request(path,
            sftp -> follow ? sftp.stat(path.toString()) : sftp.lstat(path.toString())));
   }

   static RemoteFileSystem of(Path path) {
      return ((RemotePath) path).getFileSystem();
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

   private static void add(Set<OpenMode> modes, Set<OpenOption> wanted, OpenOption option, OpenMode mode) {
      if (wanted.contains(option)) modes.add(mode);
   }

   private static void run(Path path, Action action) throws IOException {
      of(path).connection().request(path, action);
   }

   @FunctionalInterface
   private interface Action extends Request<Void> {

      void perform(SftpClient sftp) throws IOException;

      @Override
      default Void run(SftpClient sftp) throws IOException {
         perform(sftp);
         return null;
      }
   }
}
