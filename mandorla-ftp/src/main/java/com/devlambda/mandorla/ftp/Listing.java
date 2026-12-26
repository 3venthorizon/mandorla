package com.devlambda.mandorla.ftp;

import com.devlambda.mandorla.core.fs.UnixAttributes;
import com.devlambda.mandorla.ftp.Entry.Kind;
import org.apache.commons.net.ftp.FTPClientConfig;
import org.apache.commons.net.ftp.FTPFile;
import org.apache.commons.net.ftp.FTPFileEntryParser;
import org.apache.commons.net.ftp.parser.CompositeFileEntryParser;
import org.apache.commons.net.ftp.parser.MLSxEntryParser;
import org.apache.commons.net.ftp.parser.NTFTPEntryParser;
import org.apache.commons.net.ftp.parser.UnixFTPEntryParser;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/// Puts together what a server tells about a folder. `MLSD` is exact, but some servers show a link to a folder as that
/// folder. `LIST` is meant for people, but shows links, modes and owners as `ls` does. Where both are there, both are
/// used, because deleting a folder must not delete what a link in it leads to.
final class Listing {

   private static final Pattern MODE = Pattern.compile("(?:^|;)unix\\.mode=0*([0-7]{1,4});", Pattern.CASE_INSENSITIVE);
   private static final Pattern ITSELF = Pattern.compile("(?:^|;)type=[cp]dir;", Pattern.CASE_INSENSITIVE);
   /// Such as `type=OS.unix=slink:target`, which the library does not understand.
   private static final Pattern OF_SYSTEM =
         Pattern.compile("^((?:[^ ;]*;)*)type=os\\.[^;]*;", Pattern.CASE_INSENSITIVE);
   private static final String WINDOWS_TIME = "MM-dd-yy hh:mma";
   private static final Pattern LS = Pattern.compile("^[-a-zA-Z][-r][-w][-xsS][-r][-w][-xsS][-r][-w][-xtT].*");

   private Listing() {
   }

   /// `unix`: the server has links. `shift` is how far the clock of `LIST` is ahead of UTC.
   static Map<String, Entry> read(List<String> mlsd, List<String> list, boolean unix, Duration shift) {
      Map<String, Entry> shown = shown(list, shift);
      if (mlsd.isEmpty()) return shown;
      Map<String, Entry> entries = new LinkedHashMap<>();
      for (String line : mlsd) {
         FTPFile file = ITSELF.matcher(facts(line)).find() ? null : parse(line);
         if (file == null || !isName(file.getName())) continue;
         Entry entry = exact(file, facts(line));
         entries.put(entry.name(), unix ? merged(entry, shown.get(entry.name())) : entry);
      }
      // ProFTPD leaves out links that lead nowhere.
      if (unix) shown.forEach(entries::putIfAbsent);
      return entries;
   }

   private static String facts(String line) {
      int space = line.indexOf(' ');
      return space < 0 ? "" : line.substring(0, space);
   }

   private static FTPFile parse(String line) {
      try {
         return MLSxEntryParser.parseEntry(OF_SYSTEM.matcher(line).replaceFirst("$1type=other;"));
      } catch (RuntimeException e) {
         return null;
      }
   }

   private static Entry exact(FTPFile file, String facts) {
      Kind kind = switch (file.getType()) {
         case FTPFile.DIRECTORY_TYPE -> Kind.FOLDER;
         case FTPFile.FILE_TYPE -> Kind.FILE;
         default -> facts.toLowerCase(Locale.ROOT).contains("link") ? Kind.LINK : Kind.OTHER;
      };
      return new Entry(file.getName(), kind, Math.max(0, file.getSize()), time(file), true, unix(file, facts),
            Optional.empty());
   }

   private static Optional<UnixAttributes> unix(FTPFile file, String facts) {
      Matcher mode = MODE.matcher(facts);
      if (!mode.find()) return Optional.empty();
      int bits = Integer.parseInt(mode.group(1), 8);
      return Optional.of(new UnixAttributes(bits, text(file.getUser()), text(file.getGroup())));
   }

   private static Entry merged(Entry exact, Entry shown) {
      if (shown == null) {
         Kind kind = exact.kind() == Kind.FOLDER ? Kind.FOLDER_OR_LINK : exact.kind();
         return new Entry(exact.name(), kind, exact.size(), exact.modified(), true, exact.unix(), exact.link());
      }
      Kind kind = shown.kind() == Kind.LINK ? Kind.LINK : exact.kind();
      return new Entry(exact.name(), kind, exact.size(), exact.modified(), true, shown.unix().or(exact::unix),
            shown.link());
   }

   /// Empty lines, totals and what else is no file are left out.
   private static Map<String, Entry> shown(List<String> list, Duration shift) {
      // The one that understands the first line is kept for the others.
      FTPFileEntryParser parser = new CompositeFileEntryParser(new FTPFileEntryParser[] {
         new UnixFTPEntryParser(utc(null)), new NTFTPEntryParser(utc(WINDOWS_TIME))});
      Map<String, Entry> entries = new LinkedHashMap<>();
      list.stream()
            .map(parser::parseFTPEntry)
            .filter(Objects::nonNull)
            .filter(f -> isName(f.getName()))
            .map(f -> shown(f, shift))
            .forEach(e -> entries.put(e.name(), e));
      return entries;
   }

   private static Entry shown(FTPFile file, Duration shift) {
      Kind kind = switch (file.getType()) {
         case FTPFile.DIRECTORY_TYPE -> Kind.FOLDER;
         case FTPFile.SYMBOLIC_LINK_TYPE -> Kind.LINK;
         case FTPFile.FILE_TYPE -> isSpecial(file.getRawListing()) ? Kind.OTHER : Kind.FILE;
         default -> Kind.OTHER;
      };
      return new Entry(file.getName(), kind, Math.max(0, file.getSize()), time(file).minus(shift), false, access(file),
            Optional.ofNullable(file.getLink()));
   }

   /// Without a format, it is the one of `ls`.
   private static FTPClientConfig utc(String format) {
      FTPClientConfig config = new FTPClientConfig();
      config.setDefaultDateFormatStr(format);
      config.setServerTimeZoneId("UTC");
      return config;
   }

   private static Optional<UnixAttributes> access(FTPFile file) {
      String line = file.getRawListing();
      if (!LS.matcher(line).matches()) return Optional.empty();
      return Optional.of(new UnixAttributes(mode(line), text(file.getUser()), text(file.getGroup())));
   }

   /// Devices, pipes and sockets.
   private static boolean isSpecial(String line) {
      return "bcps".indexOf(line.charAt(0)) >= 0;
   }

   /// From `drwxr-sr-t`.
   private static int mode(String line) {
      int mode = 0;
      for (int i = 1; i <= 9; i++) {
         char c = line.charAt(i);
         mode = mode << 1 | (c == '-' || c == 'S' || c == 'T' ? 0 : 1);
      }
      if ("sS".indexOf(line.charAt(3)) >= 0) mode |= 04000;
      if ("sS".indexOf(line.charAt(6)) >= 0) mode |= 02000;
      if ("tT".indexOf(line.charAt(9)) >= 0) mode |= 01000;
      return mode;
   }

   /// Names with a slash cannot exist: a server that sends one is up to something.
   private static boolean isName(String name) {
      return name != null && !name.isEmpty() && !name.contains("/") && !".".equals(name) && !"..".equals(name);
   }

   private static Instant time(FTPFile file) {
      Instant time = file.getTimestampInstant();
      return time == null ? Instant.EPOCH : time.truncatedTo(ChronoUnit.SECONDS);
   }

   private static String text(String name) {
      return name == null ? "" : name;
   }
}
