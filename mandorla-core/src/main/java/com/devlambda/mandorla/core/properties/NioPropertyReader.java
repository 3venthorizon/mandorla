package com.devlambda.mandorla.core.properties;

import com.devlambda.mandorla.core.fs.DosFlag;
import com.devlambda.mandorla.core.fs.FileEntry;
import com.devlambda.mandorla.core.fs.UnixAttributes;
import com.devlambda.mandorla.core.properties.FileProperties.Detail;
import com.devlambda.mandorla.core.properties.Summary.Setting;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.DosFileAttributes;
import java.nio.file.attribute.FileTime;
import java.nio.file.attribute.UserDefinedFileAttributeView;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/// Reads whatever views the file system offers. A server's file system answers the basic and Unix questions only.
public final class NioPropertyReader implements PropertyReader {

   private static final LinkOption NOFOLLOW = LinkOption.NOFOLLOW_LINKS;

   @Override
   public FileProperties read(FileEntry entry) throws IOException {
      Path path = entry.path();
      BasicFileAttributes basic = Files.readAttributes(path, BasicFileAttributes.class, NOFOLLOW);
      Optional<Set<DosFlag>> flags = flags(path);
      Map<String, Object> unix = unix(path);
      FileTime modified = basic.lastModifiedTime();
      // Without a birth time, systems give the modified time; on Windows the two may well be equal.
      boolean created = flags.isPresent() || !basic.creationTime().equals(modified);
      return new FileProperties(entry, basic.isDirectory() ? 0 : basic.size(), modified.toInstant(),
            created ? Optional.of(basic.creationTime().toInstant()) : Optional.empty(),
            accessed(basic), time(unix.get("ctime")), type(entry),
            target(path, basic), owner(path, entry), entry.unix(), flags, details(path, unix, flags.isPresent()));
   }

   @Override
   public Summary summarize(List<FileEntry> entries) throws IOException {
      int folders = (int) entries.stream()
            .filter(FileEntry::directory)
            .count();
      long size = entries.stream()
            .filter(e -> !e.directory())
            .mapToLong(FileEntry::size)
            .sum();
      Comparator<Instant> order = Comparator.naturalOrder();
      Instant earliest = entries.stream()
            .map(FileEntry::modified)
            .min(order)
            .orElse(Instant.EPOCH);
      Instant latest = entries.stream()
            .map(FileEntry::modified)
            .max(order)
            .orElse(Instant.EPOCH);
      List<UnixAttributes> unix = entries.stream()
            .flatMap(e -> e.unix().stream())
            .toList();
      return new Summary(List.copyOf(entries), entries.size() - folders, folders, size, earliest, latest,
            settings(entries), unix);
   }

   private static Map<DosFlag, Setting> settings(List<FileEntry> entries) throws IOException {
      Map<DosFlag, Setting> settings = new EnumMap<>(DosFlag.class);
      for (FileEntry entry : entries) {
         Optional<Set<DosFlag>> flags = flags(entry.path());
         if (flags.isEmpty()) return Map.of();
         for (DosFlag flag : DosFlag.values()) {
            Setting own = flags.get().contains(flag) ? Setting.ON : Setting.OFF;
            settings.merge(flag, own, (a, b) -> a == b ? a : Setting.MIXED);
         }
      }
      return settings;
   }

   static boolean hasFlags(Path path) {
      Set<String> views = path.getFileSystem().supportedFileAttributeViews();
      return views.contains("dos") && !views.contains("posix");
   }

   private static Optional<Set<DosFlag>> flags(Path path) throws IOException {
      if (!hasFlags(path)) return Optional.empty();
      DosFileAttributes dos = Files.readAttributes(path, DosFileAttributes.class, NOFOLLOW);
      Set<DosFlag> flags = EnumSet.noneOf(DosFlag.class);
      if (dos.isReadOnly()) flags.add(DosFlag.READ_ONLY);
      if (dos.isHidden()) flags.add(DosFlag.HIDDEN);
      if (dos.isSystem()) flags.add(DosFlag.SYSTEM);
      if (dos.isArchive()) flags.add(DosFlag.ARCHIVE);
      return Optional.of(flags);
   }

   /// Empty where the `unix` view lacks these, as on a server.
   private static Map<String, Object> unix(Path path) {
      if (!path.getFileSystem().supportedFileAttributeViews().contains("unix")) return Map.of();
      try {
         return Files.readAttributes(path, "unix:ino,dev,nlink,ctime", NOFOLLOW);
      } catch (IOException | UnsupportedOperationException | IllegalArgumentException _) {
         return Map.of();
      }
   }

   private static Optional<Instant> time(Object value) {
      return value instanceof FileTime time ? Optional.of(time.toInstant()) : Optional.empty();
   }

   private static Optional<String> type(FileEntry entry) {
      if (entry.directory()) return Optional.empty();
      try {
         return Optional.ofNullable(Files.probeContentType(entry.path()));
      } catch (IOException | RuntimeException _) {
         return Optional.empty();
      }
   }

   /// NIO gives the beginning of 1970 where it is not known, as over FTP.
   private static Optional<Instant> accessed(BasicFileAttributes basic) {
      Instant time = basic.lastAccessTime().toInstant();
      return time.equals(Instant.EPOCH) ? Optional.empty() : Optional.of(time);
   }

   private static Optional<String> target(Path path, BasicFileAttributes basic) {
      if (!basic.isSymbolicLink()) return Optional.empty();
      try {
         return Optional.of(Files.readSymbolicLink(path).toString());
      } catch (IOException | UnsupportedOperationException _) {
         return Optional.empty();
      }
   }

   private static Optional<String> owner(Path path, FileEntry entry) {
      if (entry.unix().isPresent()) return Optional.of(entry.unix().get().owner());
      if (!path.getFileSystem().supportedFileAttributeViews().contains("owner")) return Optional.empty();
      try {
         return Optional.of(Files.getOwner(path, NOFOLLOW).getName());
      } catch (IOException | UnsupportedOperationException _) {
         return Optional.empty();
      }
   }

   private static List<Detail> details(Path path, Map<String, Object> unix, boolean windows) {
      List<Detail> details = new ArrayList<>();
      if (unix.get("ino") != null) details.add(new Detail("Inode", String.valueOf(unix.get("ino"))));
      if (unix.get("dev") instanceof Long dev) details.add(new Detail("Device", device(dev)));
      if (unix.get("nlink") != null) details.add(new Detail("Hard links", String.valueOf(unix.get("nlink"))));
      List<String> named = userAttributes(path);
      // On Windows these are the alternate data streams, such as the mark of a download.
      if (!named.isEmpty()) details.add(new Detail(windows ? "Streams" : "Extended attributes",
            String.join(", ", named)));
      return details;
   }

   /// `major,minor`, as `ls -l` shows a device, in the encoding of Linux.
   static String device(long dev) {
      long major = (dev >>> 8) & 0xfff | (dev >>> 32) & 0xfffff000L;
      long minor = dev & 0xff | (dev >>> 12) & 0xffffff00L;
      return major + "," + minor;
   }

   private static List<String> userAttributes(Path path) {
      if (!path.getFileSystem().supportedFileAttributeViews().contains("user")) return List.of();
      try {
         UserDefinedFileAttributeView view = Files.getFileAttributeView(path, UserDefinedFileAttributeView.class,
               NOFOLLOW);
         if (view == null) return List.of();
         return view.list().stream()
               .sorted()
               .toList();
      } catch (IOException | UnsupportedOperationException | SecurityException _) {
         return List.of();
      }
   }
}
