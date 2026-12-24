package com.devlambda.mandorla.archive;

import com.devlambda.mandorla.core.fs.ArchiveFormat;
import org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry;
import org.apache.commons.compress.archivers.sevenz.SevenZFile;
import org.apache.commons.compress.archivers.tar.TarArchiveEntry;
import org.apache.commons.compress.archivers.tar.TarFile;
import org.apache.commons.compress.archivers.zip.ZipArchiveEntry;
import org.apache.commons.compress.archivers.zip.ZipFile;

import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/// One open archive file. Entries are known by their place in it, which is the same each time the file is opened.
interface Reader extends Closeable {

   List<Item> items() throws IOException;

   InputStream open(int ordinal) throws IOException;

   /// A tar that was compressed is read from its decompressed copy, `file`.
   static Reader open(Path file, ArchiveFormat format) throws IOException {
      return switch (format) {
         case ZIP -> new Zip(ZipFile.builder().setPath(file).get());
         case SEVEN_Z -> new SevenZ(SevenZFile.builder().setPath(file).get());
         case TAR, TAR_GZ, TAR_BZ2, TAR_XZ -> new Tar(new TarFile(file));
      };
   }

   /// `name` as the archive has it. `target` is where a link points, for a hard link the name of another entry.
   record Item(int ordinal, String name, Kind kind, long size, Instant modified, String target) {
   }

   enum Kind { FILE, FOLDER, LINK, HARD_LINK }

   final class Zip implements Reader {

      private final ZipFile zip;
      private final List<ZipArchiveEntry> entries;

      Zip(ZipFile zip) {
         this.zip = zip;
         this.entries = Collections.list(zip.getEntries());
      }

      @Override
      public List<Item> items() throws IOException {
         List<Item> items = new ArrayList<>();
         for (int i = 0; i < entries.size(); i++) {
            ZipArchiveEntry entry = entries.get(i);
            boolean link = entry.isUnixSymlink();
            Kind kind = link ? Kind.LINK : Kind.FILE;
            if (entry.isDirectory()) kind = Kind.FOLDER;
            items.add(new Item(i, entry.getName(), kind, Math.max(0, entry.getSize()), time(entry.getTime()),
                  link ? zip.getUnixSymlink(entry) : null));
         }
         return items;
      }

      @Override
      public InputStream open(int ordinal) throws IOException {
         return zip.getInputStream(entries.get(ordinal));
      }

      @Override
      public void close() throws IOException {
         zip.close();
      }
   }

   final class SevenZ implements Reader {

      private final SevenZFile file;
      private final List<SevenZArchiveEntry> entries = new ArrayList<>();

      SevenZ(SevenZFile file) {
         this.file = file;
         file.getEntries().forEach(entries::add);
      }

      @Override
      public List<Item> items() {
         List<Item> items = new ArrayList<>();
         for (int i = 0; i < entries.size(); i++) {
            SevenZArchiveEntry entry = entries.get(i);
            if (entry.isAntiItem()) continue;
            Instant modified = entry.getHasLastModifiedDate() ? entry.getLastModifiedTime().toInstant() : Instant.EPOCH;
            items.add(new Item(i, entry.getName(), entry.isDirectory() ? Kind.FOLDER : Kind.FILE, entry.getSize(),
                  modified, null));
         }
         return items;
      }

      /// Reading the entries in their order decompresses each part of the archive once.
      @Override
      public InputStream open(int ordinal) throws IOException {
         return file.getInputStream(entries.get(ordinal));
      }

      @Override
      public void close() throws IOException {
         file.close();
      }
   }

   final class Tar implements Reader {

      private final TarFile tar;
      private final List<TarArchiveEntry> entries;

      Tar(TarFile tar) {
         this.tar = tar;
         this.entries = tar.getEntries();
      }

      /// Devices and pipes are left out: they hold nothing to copy.
      @Override
      public List<Item> items() {
         List<Item> items = new ArrayList<>();
         for (int i = 0; i < entries.size(); i++) {
            TarArchiveEntry entry = entries.get(i);
            Kind kind;
            if (entry.isDirectory()) kind = Kind.FOLDER;
            else if (entry.isSymbolicLink()) kind = Kind.LINK;
            else if (entry.isLink()) kind = Kind.HARD_LINK;
            else if (entry.isFile() && !special(entry)) kind = Kind.FILE;
            else continue;
            boolean linked = kind == Kind.LINK || kind == Kind.HARD_LINK;
            items.add(new Item(i, entry.getName(), kind, entry.getSize(), entry.getLastModifiedTime().toInstant(),
                  linked ? entry.getLinkName() : null));
         }
         return items;
      }

      private static boolean special(TarArchiveEntry entry) {
         return entry.isCharacterDevice() || entry.isBlockDevice() || entry.isFIFO();
      }

      @Override
      public InputStream open(int ordinal) throws IOException {
         return tar.getInputStream(entries.get(ordinal));
      }

      @Override
      public void close() throws IOException {
         tar.close();
      }
   }

   private static Instant time(long millis) {
      return millis < 0 ? Instant.EPOCH : Instant.ofEpochMilli(millis);
   }
}
