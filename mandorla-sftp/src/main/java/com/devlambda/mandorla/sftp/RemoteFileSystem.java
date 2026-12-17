package com.devlambda.mandorla.sftp;

import com.devlambda.mandorla.core.fs.FileSource.Space;
import com.devlambda.mandorla.core.fs.UnixAttributes;
import com.devlambda.mandorla.core.server.Server;
import org.apache.sshd.sftp.client.SftpClient;
import org.apache.sshd.sftp.client.SftpClient.Attributes;
import org.apache.sshd.sftp.client.SftpClient.DirEntry;
import org.apache.sshd.sftp.client.extensions.openssh.OpenSSHStatExtensionInfo;
import org.apache.sshd.sftp.client.extensions.openssh.OpenSSHStatPathExtension;

import java.io.IOException;
import java.nio.file.FileStore;
import java.nio.file.FileSystem;
import java.nio.file.Path;
import java.nio.file.PathMatcher;
import java.nio.file.WatchService;
import java.nio.file.attribute.GroupPrincipal;
import java.nio.file.attribute.UserPrincipal;
import java.nio.file.attribute.UserPrincipalLookupService;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/// The files of one server. It outlives its connection, so paths stay valid when that is lost and made again.
final class RemoteFileSystem extends FileSystem {

   /// What `ls -l` shows: mode, links, owner, group, size. Meant for people, so it may look different.
   private static final Pattern LISTED =
         Pattern.compile("^[-a-zA-Z?][-rwxsStTlL]{9}[.+@]?\\s+\\S+\\s+(\\S+)\\s+(\\S+)\\s+\\d+(?:,\\s*\\d+)?\\s.*",
               Pattern.DOTALL);

   private final Server server;
   private final SshConnection connection;
   private final Map<Integer, String> users = new ConcurrentHashMap<>();
   private final Map<Integer, String> groups = new ConcurrentHashMap<>();

   RemoteFileSystem(Server server, SshConnection connection) {
      this.server = server;
      this.connection = connection;
   }

   Server server() {
      return server;
   }

   SshConnection connection() {
      return connection;
   }

   /// What is in a folder, without itself and its parent. Names with a slash cannot exist: a server that sends one
   /// is up to something.
   List<DirEntry> entries(Path directory) throws IOException {
      return everything(directory).stream()
            .filter(e -> !e.getFilename().isEmpty() && !e.getFilename().contains("/"))
            .filter(e -> !".".equals(e.getFilename()) && !"..".equals(e.getFilename()))
            .toList();
   }

   UnixAttributes unix(Attributes raw) {
      return new UnixAttributes(raw.getPermissions(), users.getOrDefault(raw.getUserId(), "" + raw.getUserId()),
            groups.getOrDefault(raw.getGroupId(), "" + raw.getGroupId()));
   }

   /// Like `unix`, but finds out the names if they are not known from a listing. Only listings tell them.
   UnixAttributes unix(Path path, Attributes raw) throws IOException {
      if (!users.containsKey(raw.getUserId()) || !groups.containsKey(raw.getGroupId())) {
         everything(path.getParent() == null ? path : path.getParent());
      }
      return unix(raw);
   }

   Optional<Space> space(Path path) {
      try {
         return connection.request(path, sftp -> space(sftp, path.toString()));
      } catch (IOException e) {
         return Optional.empty();
      }
   }

   private static Optional<Space> space(SftpClient sftp, String path) throws IOException {
      OpenSSHStatPathExtension extension = sftp.getExtension(OpenSSHStatPathExtension.class);
      if (extension == null || !extension.isSupported()) return Optional.empty();
      OpenSSHStatExtensionInfo info = extension.stat(path);
      return Optional.of(new Space(info.f_blocks * info.f_frsize, info.f_bavail * info.f_frsize));
   }

   Path realPath(Path path) throws IOException {
      return getPath(connection.request(path, sftp -> sftp.canonicalPath(path.toString())));
   }

   /// Also when signed in as someone else, or by another name of the server.
   boolean isSameServer(RemoteFileSystem other) {
      return other == this || server.host().equals(other.server.host()) && server.port() == other.server.port()
            || connection.hasSameHostKey(other.connection);
   }

   @Override
   public RemoteProvider provider() {
      return RemoteProvider.INSTANCE;
   }

   /// Never closed: without a connection, every use fails.
   @Override
   public void close() {
      connection.close();
   }

   @Override
   public boolean isOpen() {
      return true;
   }

   @Override
   public boolean isReadOnly() {
      return false;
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
      return Set.of("basic", "posix", "unix");
   }

   @Override
   public Path getPath(String first, String... more) {
      StringBuilder text = new StringBuilder(first);
      for (String part : more) {
         text.append(text.isEmpty() || part.isEmpty() ? "" : "/").append(part);
      }
      return new RemotePath(this, text.toString());
   }

   @Override
   public PathMatcher getPathMatcher(String pattern) {
      throw new UnsupportedOperationException();
   }

   /// Whether they exist is only known once one is used.
   @Override
   public UserPrincipalLookupService getUserPrincipalLookupService() {
      return new UserPrincipalLookupService() {

         @Override
         public UserPrincipal lookupPrincipalByName(String name) {
            return new RemoteAttributes.Account(name);
         }

         @Override
         public GroupPrincipal lookupPrincipalByGroupName(String group) {
            return new RemoteAttributes.Account(group);
         }
      };
   }

   @Override
   public WatchService newWatchService() {
      throw new UnsupportedOperationException();
   }

   private List<DirEntry> everything(Path directory) throws IOException {
      List<DirEntry> entries = connection.request(directory, sftp -> list(sftp, directory.toString()));
      entries.forEach(this::learnNames);
      return entries;
   }

   private static List<DirEntry> list(SftpClient sftp, String directory) throws IOException {
      List<DirEntry> entries = new ArrayList<>();
      sftp.readDir(directory).forEach(entries::add);
      return entries;
   }

   private void learnNames(DirEntry entry) {
      Matcher line = LISTED.matcher(String.valueOf(entry.getLongFilename()));
      if (line.matches()) {
         users.put(entry.getAttributes().getUserId(), line.group(1));
         groups.put(entry.getAttributes().getGroupId(), line.group(2));
      }
   }
}
