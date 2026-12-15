package com.devlambda.mandorla.core.preview;

import com.devlambda.mandorla.core.fs.FileEntry;
import com.devlambda.mandorla.core.fs.FileSource;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.Charset;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/// Recognizes files by their content, not by their name.
public final class FilePreviewer implements Previewer {

   private static final int MOST_TEXT = 512 * 1024;
   private static final long BIGGEST_PICTURE = 64L * 1024 * 1024;
   private static final int LONGEST_LINE = 2000;
   /// Starts the colour codes in captured terminal output.
   private static final int ESCAPE = 27;
   /// Of Windows: the content is elsewhere, and reading it would download it.
   private static final int OFFLINE = 0x1000;
   private static final int RECALL_ON_DATA_ACCESS = 0x400000;

   private final FileSource source;

   public FilePreviewer(FileSource source) {
      this.source = source;
   }

   @Override
   public Preview preview(FileEntry entry) throws IOException {
      if (entry.directory()) {
         return new Preview.Folder(source.list(entry.path()).size());
      }
      if (!Files.isRegularFile(entry.path())) {
         return new Preview.None("No preview");
      }
      if (isOnlineOnly(entry.path())) {
         return new Preview.None("Only available online");
      }
      try (InputStream in = Files.newInputStream(entry.path())) {
         return preview(entry, in);
      }
   }

   private static Preview preview(FileEntry entry, InputStream in) throws IOException {
      byte[] start = in.readNBytes(MOST_TEXT);
      if (start.length == 0) {
         return new Preview.None("Empty file");
      }
      if (isPicture(start, entry.name())) {
         return entry.size() > BIGGEST_PICTURE ? new Preview.None("Too large to preview") : picture(start, in);
      }
      Charset charset = charset(start);
      if (charset == null) {
         return new Preview.None("No preview");
      }
      return new Preview.Text(lines(new String(start, charset)), in.read() < 0);
   }

   private static Preview picture(byte[] start, InputStream in) throws IOException {
      byte[] rest = in.readAllBytes();
      byte[] data = Arrays.copyOf(start, start.length + rest.length);
      System.arraycopy(rest, 0, data, start.length, rest.length);
      return new Preview.Picture(data, Exif.rotation(data));
   }

   private static boolean isPicture(byte[] b, String name) {
      return startsWith(b, 0x89, 'P', 'N', 'G') || startsWith(b, 0xFF, 0xD8, 0xFF) || startsWith(b, 'G', 'I', 'F', '8')
            || startsWith(b, 'B', 'M') && name.toLowerCase(Locale.ROOT).endsWith(".bmp");
   }

   /// Null if this is not text.
   private static Charset charset(byte[] b) {
      if (startsWith(b, 0xFF, 0xFE) || startsWith(b, 0xFE, 0xFF)) {
         return StandardCharsets.UTF_16;
      }
      int control = 0;
      for (byte c : b) {
         if (c == 0) {
            return null;
         }
         if (c > 0 && c < 32 && c != ESCAPE && "\t\n\r\f".indexOf(c) < 0) {
            control++;
         }
      }
      if (control > b.length / 100) {
         return null;
      }
      return isUtf8(b) ? StandardCharsets.UTF_8 : Charset.forName("windows-1252");
   }

   /// A character cut off by the end of `b` is fine.
   private static boolean isUtf8(byte[] b) {
      CharsetDecoder decoder = StandardCharsets.UTF_8.newDecoder();
      return !decoder.decode(ByteBuffer.wrap(b), CharBuffer.allocate(b.length), false).isError();
   }

   private static List<String> lines(String text) {
      String content = text.startsWith("﻿") ? text.substring(1) : text;
      return content.lines().map(l -> l.length() > LONGEST_LINE ? l.substring(0, LONGEST_LINE) + "…" : l).toList();
   }

   private static boolean startsWith(byte[] b, int... expected) {
      for (int i = 0; i < expected.length; i++) {
         if (i >= b.length || (b[i] & 0xFF) != expected[i]) {
            return false;
         }
      }
      return true;
   }

   private static boolean isOnlineOnly(Path file) {
      try {
         return Files.getAttribute(file, "dos:attributes") instanceof Integer flags
               && (flags & (OFFLINE | RECALL_ON_DATA_ACCESS)) != 0;
      } catch (IOException | UnsupportedOperationException | IllegalArgumentException e) {
         return false;
      }
   }
}
