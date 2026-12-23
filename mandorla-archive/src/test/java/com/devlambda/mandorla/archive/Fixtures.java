package com.devlambda.mandorla.archive;

import org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry;
import org.apache.commons.compress.archivers.sevenz.SevenZOutputFile;
import org.apache.commons.compress.archivers.tar.TarArchiveEntry;
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream;
import org.apache.commons.compress.archivers.zip.ZipArchiveEntry;
import org.apache.commons.compress.archivers.zip.ZipArchiveOutputStream;
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorOutputStream;
import org.apache.commons.compress.compressors.gzip.GzipCompressorOutputStream;
import org.apache.commons.compress.compressors.xz.XZCompressorOutputStream;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/// Archives made for a test. A name ending in `/` is a folder; `->` in the content makes a link, `=>` a hard link.
final class Fixtures {

   static final Instant TIME = Instant.parse("2024-03-01T10:15:30Z");

   private Fixtures() {
   }

   static Map<String, Object> entries(Object... pairs) {
      Map<String, Object> entries = new LinkedHashMap<>();
      for (int i = 0; i < pairs.length; i += 2) {
         entries.put((String) pairs[i], pairs[i + 1]);
      }
      return entries;
   }

   static Path write(Path file, Map<String, Object> entries) throws IOException {
      String name = file.getFileName().toString();
      if (name.endsWith(".zip")) zip(file, entries);
      else if (name.endsWith(".7z")) sevenZ(file, entries);
      else tar(file, entries);
      return file;
   }

   private static void zip(Path file, Map<String, Object> entries) throws IOException {
      try (ZipArchiveOutputStream zip = new ZipArchiveOutputStream(file)) {
         for (Map.Entry<String, Object> entry : entries.entrySet()) {
            ZipArchiveEntry item = new ZipArchiveEntry(entry.getKey());
            item.setTime(TIME.toEpochMilli());
            zip.putArchiveEntry(item);
            if (!entry.getKey().endsWith("/")) zip.write(bytes(entry.getValue()));
            zip.closeArchiveEntry();
         }
      }
   }

   private static void sevenZ(Path file, Map<String, Object> entries) throws IOException {
      try (SevenZOutputFile sevenZ = new SevenZOutputFile(file.toFile())) {
         for (Map.Entry<String, Object> entry : entries.entrySet()) {
            boolean folder = entry.getKey().endsWith("/");
            SevenZArchiveEntry item = new SevenZArchiveEntry();
            item.setName(folder ? entry.getKey().substring(0, entry.getKey().length() - 1) : entry.getKey());
            item.setDirectory(folder);
            item.setLastModifiedTime(FileTime.from(TIME));
            sevenZ.putArchiveEntry(item);
            if (!folder) sevenZ.write(bytes(entry.getValue()));
            sevenZ.closeArchiveEntry();
         }
      }
   }

   private static void tar(Path file, Map<String, Object> entries) throws IOException {
      try (OutputStream out = compressed(file); TarArchiveOutputStream tar = new TarArchiveOutputStream(out)) {
         tar.setLongFileMode(TarArchiveOutputStream.LONGFILE_POSIX);
         for (Map.Entry<String, Object> entry : entries.entrySet()) {
            String content = entry.getValue() instanceof String text ? text : null;
            TarArchiveEntry item;
            if (content != null && content.startsWith("->")) {
               item = new TarArchiveEntry(entry.getKey(), TarArchiveEntry.LF_SYMLINK);
               item.setLinkName(content.substring(2));
            } else if (content != null && content.startsWith("=>")) {
               item = new TarArchiveEntry(entry.getKey(), TarArchiveEntry.LF_LINK);
               item.setLinkName(content.substring(2));
            } else {
               item = new TarArchiveEntry(entry.getKey());
               if (!entry.getKey().endsWith("/")) item.setSize(bytes(entry.getValue()).length);
            }
            item.setModTime(FileTime.from(TIME));
            tar.putArchiveEntry(item);
            if (!item.isSymbolicLink() && !item.isLink() && !item.isDirectory()) tar.write(bytes(entry.getValue()));
            tar.closeArchiveEntry();
         }
      }
   }

   private static OutputStream compressed(Path file) throws IOException {
      String name = file.getFileName().toString();
      OutputStream out = Files.newOutputStream(file);
      if (name.endsWith(".gz")) return new GzipCompressorOutputStream(out);
      if (name.endsWith(".bz2")) return new BZip2CompressorOutputStream(out);
      if (name.endsWith(".xz")) return new XZCompressorOutputStream(out);
      return out;
   }

   private static byte[] bytes(Object content) {
      if (content instanceof byte[] raw) return raw;
      return content == null ? new byte[0] : content.toString().getBytes(StandardCharsets.UTF_8);
   }
}
