package com.devlambda.mandorla.ftp;

import com.devlambda.mandorla.core.server.Server;
import com.devlambda.mandorla.ftp.Entry.Kind;

import java.io.IOException;
import java.nio.file.FileStore;
import java.nio.file.FileSystem;
import java.nio.file.FileSystemException;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.PathMatcher;
import java.nio.file.WatchService;
import java.nio.file.attribute.GroupPrincipal;
import java.nio.file.attribute.UserPrincipal;
import java.nio.file.attribute.UserPrincipalLookupService;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentSkipListMap;
import java.util.concurrent.atomic.AtomicLong;

/// The files of one server. It outlives its connections, so paths stay valid when these are lost and made again.
///
/// FTP has no reliable way to ask about one file, so everything is read from the listing of its folder. As a job asks
/// for many files of a folder one after the other, listings are kept for a moment, and our own changes noted in them.
final class FtpFileSystem extends FileSystem {

   private static final Duration KEPT = Duration.ofSeconds(2);
   /// So that a folder that takes long to list is not listed all the time.
   private static final int KEPT_LONGER = 10;
   private static final int MOST_KEPT = 200;
   /// Listings show no time of the day for older files.
   private static final Duration WITH_TIME = Duration.ofDays(150);
   private static final Duration ZONE_STEP = Duration.ofMinutes(15);

   private final Server server;
   private final FtpConnection connection;
   private final Map<Path, Kept> listings = new ConcurrentHashMap<>();
   /// A listing that was under way during a change may be out of date.
   private final AtomicLong changes = new AtomicLong();
   private volatile boolean windows;
   /// Whether it tells the exact time of a file.
   private volatile boolean dated;
   private volatile Duration shift;

   FtpFileSystem(Server server, FtpConnection connection) {
      this.server = server;
      this.connection = connection;
   }

   Server server() {
      return server;
   }

   FtpConnection connection() {
      return connection;
   }

   /// What is in the folder now.
   Collection<Entry> entries(Path folder) throws IOException {
      return fetch(folder).values();
   }

   /// Of a link, what it tells about itself.
   Entry entry(Path path) throws IOException {
      Path absolute = path.toAbsolutePath().normalize();
      Path parent = absolute.getParent();
      if (parent == null) return Entry.folder("");
      Map<String, Entry> siblings;
      try {
         siblings = listing(parent);
      } catch (FileSystemException e) {
         // It may still be possible to go through a folder that cannot be listed, as to one's own on some servers.
         if (entry(parent).kind() == Kind.FILE) throw new NoSuchFileException(path.toString());
         if (isFolder(absolute)) return Entry.folder(absolute.getFileName().toString());
         throw e;
      }
      Entry entry = siblings.get(absolute.getFileName().toString());
      if (entry == null) throw new NoSuchFileException(path.toString());
      return entry;
   }

   /// What a link leads to.
   Entry followed(Path path) throws IOException {
      Entry entry = entry(path);
      if (entry.kind() != Kind.LINK) return entry;
      if (isFolder(path)) return Entry.folder(entry.name());
      String size = connection.request(path, client -> client.getSize(path.toString()));
      if (size == null) throw new NoSuchFileException(path.toString());
      return new Entry(entry.name(), Kind.FILE, Long.parseLong(size.strip()), entry.modified(), false, entry.unix(),
            Optional.empty());
   }

   boolean isFolder(Path path) throws IOException {
      return connection.request(path, client -> client.visit(path, () -> true) != null);
   }

   /// The time to the second if the server tells it. Asked only when needed, as it takes a request for each file.
   Instant modified(Path path, Entry entry) {
      if (entry.exact() || entry.kind() != Kind.FILE) return entry.modified();
      try {
         Instant exact = connection.request(path, client -> client.mdtmInstant(path.toString()));
         if (exact == null) return entry.modified();
         Instant time = exact.truncatedTo(ChronoUnit.SECONDS);
         Map<String, Entry> siblings = kept(path.toAbsolutePath().normalize().getParent());
         if (siblings != null) siblings.replace(entry.name(), entry, entry.modified(time));
         return time;
      } catch (IOException e) {
         return entry.modified();
      }
   }

   /// `entry` is what is at the path from now on, or null if nothing is.
   void changed(Path path, Entry entry) {
      Path absolute = path.toAbsolutePath().normalize();
      changes.incrementAndGet();
      listings.keySet().removeIf(p -> p.startsWith(absolute));
      Map<String, Entry> siblings = absolute.getParent() == null ? null : kept(absolute.getParent());
      if (siblings == null) return;
      siblings.remove(absolute.getFileName().toString());
      if (entry != null) siblings.put(entry.name(), entry);
   }

   void arrived(Path path, long size) {
      Entry file = new Entry(path.getFileName().toString(), Kind.FILE, size, Instant.EPOCH, false, Optional.empty(),
            Optional.empty());
      if (dated) changed(path, file);
      else outdated(path);
   }

   /// Something about the file is different, and the next look has to find out what.
   void outdated(Path path) {
      changes.incrementAndGet();
      Path parent = path.toAbsolutePath().normalize().getParent();
      if (parent != null) listings.remove(parent);
   }

   private Map<String, Entry> kept(Path folder) {
      Kept kept = listings.get(folder);
      return kept == null || System.nanoTime() - kept.until() > 0 ? null : kept.entries();
   }

   private Map<String, Entry> listing(Path folder) throws IOException {
      Map<String, Entry> kept = kept(folder);
      return kept == null ? fetch(folder) : kept;
   }

   private Map<String, Entry> fetch(Path folder) throws IOException {
      Path absolute = folder.toAbsolutePath().normalize();
      long before = changes.get();
      long start = System.nanoTime();
      Map<String, Entry> entries;
      try {
         entries = connection.request(absolute, client -> list(client, absolute));
      } catch (RefusedException e) {
         // Many servers do not say that there is no such folder.
         if (absolute.getParent() != null) entry(absolute);
         throw e;
      }
      long now = System.nanoTime();
      if (listings.size() >= MOST_KEPT) listings.clear();
      long until = now + KEPT.toNanos() + KEPT_LONGER * (now - start);
      if (changes.get() == before) listings.put(absolute, new Kept(entries, until));
      return entries;
   }

   /// Goes to the folder first, as many servers take a path after the command for a pattern or for options.
   private Map<String, Entry> list(FtpClient client, Path folder) throws IOException {
      Map<String, Entry> entries = client.visit(folder, () -> listHere(client, folder));
      if (entries == null) throw FtpConnection.refusal(client, folder);
      return entries;
   }

   private Map<String, Entry> listHere(FtpClient client, Path folder) throws IOException {
      windows = client.windows();
      dated = client.hasFeature("MDTM");
      boolean exact = client.hasFeature("MLST");
      List<String> mlsd = exact ? FtpConnection.lines(client, "MLSD", null, folder) : List.of();
      List<String> list = exact && windows ? List.of() : shown(client, folder, exact);
      if (!exact && shift == null) shift = findShift(client, folder, list);
      Duration known = shift == null ? Duration.ZERO : shift;
      Comparator<String> order = windows ? String.CASE_INSENSITIVE_ORDER : Comparator.naturalOrder();
      Map<String, Entry> entries = new ConcurrentSkipListMap<>(order);
      entries.putAll(Listing.read(mlsd, list, !windows, known));
      return entries;
   }

   private List<String> shown(FtpClient client, Path folder, boolean spare) throws IOException {
      try {
         return FtpConnection.lines(client, "LIST", windows ? null : "-a", folder);
      } catch (FileSystemException e) {
         if (spare) return List.of();
         throw e;
      }
   }

   /// `LIST` shows the time of the server's own zone, without saying which that is. So compare one file. Null if there
   /// is none to compare.
   private static Duration findShift(FtpClient client, Path folder, List<String> list) throws IOException {
      if (!client.hasFeature("MDTM")) return Duration.ZERO;
      Instant recent = Instant.now().minus(WITH_TIME);
      Optional<Entry> sample = Listing.read(List.of(), list, true, Duration.ZERO).values().stream()
            .filter(e -> e.kind() == Kind.FILE && e.modified().isAfter(recent))
            .findFirst();
      if (sample.isEmpty()) return null;
      Instant exact = client.mdtmInstant(folder.resolve(sample.get().name()).toString());
      if (exact == null) return null;
      double steps = (double) Duration.between(exact, sample.get().modified()).toSeconds() / ZONE_STEP.toSeconds();
      return ZONE_STEP.multipliedBy(Math.round(steps));
   }

   /// Follows links only as far as the server tells.
   Path realPath(Path path) throws IOException {
      Path absolute = path.toAbsolutePath().normalize();
      String folder = connection.request(absolute, client -> enter(client, absolute));
      if (folder != null) return getPath(folder);
      entry(absolute);
      return realPath(absolute.getParent()).resolve(absolute.getFileName().toString());
   }

   /// Null if it is no folder.
   private static String enter(FtpClient client, Path path) throws IOException {
      return client.visit(path, client::printWorkingDirectory);
   }

   /// The folder in which the server put us after signing in.
   Path home() throws IOException {
      String home = connection.request(getPath("/"), FtpClient::home);
      return getPath(home == null || !home.startsWith("/") ? "/" : home);
   }

   @Override
   public FtpProvider provider() {
      return FtpProvider.INSTANCE;
   }

   /// Never closed: without a connection, every use fails.
   @Override
   public void close() {
      listings.clear();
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
      return windows ? Set.of("basic") : Set.of("basic", "posix", "unix");
   }

   @Override
   public Path getPath(String first, String... more) {
      StringBuilder text = new StringBuilder(first);
      for (String part : more) {
         text.append(text.isEmpty() || part.isEmpty() ? "" : "/").append(part);
      }
      return new FtpPath(this, text.toString());
   }

   @Override
   public PathMatcher getPathMatcher(String pattern) {
      throw new UnsupportedOperationException();
   }

   @Override
   public UserPrincipalLookupService getUserPrincipalLookupService() {
      return new UserPrincipalLookupService() {

         @Override
         public UserPrincipal lookupPrincipalByName(String name) {
            return new FtpAttributes.Account(name);
         }

         @Override
         public GroupPrincipal lookupPrincipalByGroupName(String group) {
            return new FtpAttributes.Account(group);
         }
      };
   }

   @Override
   public WatchService newWatchService() {
      throw new UnsupportedOperationException();
   }

   private record Kept(Map<String, Entry> entries, long until) {
   }
}
