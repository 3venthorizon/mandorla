package com.devlambda.mandorla.app;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.invoke.MethodHandle;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.stream.Stream;

import static java.lang.foreign.ValueLayout.ADDRESS;
import static java.lang.foreign.ValueLayout.JAVA_INT;
import static java.lang.foreign.ValueLayout.JAVA_LONG;

/// Tells whether Windows would really keep a deleted file. Its delete call reports success either way, and
/// deletes permanently when the bin is turned off for the drive, missing (network, some USB), or too small.
final class RecycleBin {

   private static final long CURRENT_USER = 0xFFFFFFFF80000001L;
   private static final long LOCAL_MACHINE = 0xFFFFFFFF80000002L;
   private static final String EXPLORER = "Software\\Microsoft\\Windows\\CurrentVersion\\Explorer\\BitBucket\\Volume\\";
   private static final String POLICIES = "Software\\Microsoft\\Windows\\CurrentVersion\\Policies\\Explorer";
   private static final String MISSING = "This drive has no Recycle Bin";
   private static final int READ_DWORD = 0x10;
   private static final int PATH_LENGTH = 32768;

   private static final MethodHandle VOLUME_PATH = function("kernel32", "GetVolumePathNameW",
         FunctionDescriptor.of(JAVA_INT, ADDRESS, ADDRESS, JAVA_INT));
   private static final MethodHandle VOLUME_NAME = function("kernel32", "GetVolumeNameForVolumeMountPointW",
         FunctionDescriptor.of(JAVA_INT, ADDRESS, ADDRESS, JAVA_INT));
   private static final MethodHandle REGISTRY_VALUE = function("advapi32", "RegGetValueW",
         FunctionDescriptor.of(JAVA_INT, JAVA_LONG, ADDRESS, ADDRESS, JAVA_INT, ADDRESS, ADDRESS, ADDRESS));

   private RecycleBin() {
   }

   /// Why the bin would not keep `path`; empty only when it is certain that it will.
   static Optional<String> objection(Path path) throws IOException {
      Optional<String> volume = volumeId(path);
      if (volume.isEmpty()) {
         return Optional.of(MISSING);
      }
      String settings = EXPLORER + volume.get();
      OptionalInt off = number(CURRENT_USER, settings, "NukeOnDelete");
      OptionalInt capacity = number(CURRENT_USER, settings, "MaxCapacity");
      if (off.isEmpty() || capacity.isEmpty()) {
         return Optional.of(MISSING);
      }
      if (off.getAsInt() != 0 || number(CURRENT_USER, POLICIES, "NoRecycleFiles").orElse(0) != 0
            || number(LOCAL_MACHINE, POLICIES, "NoRecycleFiles").orElse(0) != 0) {
         return Optional.of("The Recycle Bin is turned off for this drive");
      }
      if (size(path) > Integer.toUnsignedLong(capacity.getAsInt()) * 1024 * 1024) {
         return Optional.of("Too big for the Recycle Bin");
      }
      return Optional.empty();
   }

   private static long size(Path path) throws IOException {
      long size = 0;
      try (Stream<Path> files = Files.walk(path)) {
         for (Path file : (Iterable<Path>) files::iterator) {
            size += Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS) ? Files.size(file) : 0;
         }
      } catch (UncheckedIOException e) {
         throw e.getCause();
      }
      return size;
   }

   /// The `{...}` in `\\?\Volume{...}\`; asks for the mount point first, as a volume can be mounted in a folder.
   private static Optional<String> volumeId(Path path) throws IOException {
      try (Arena arena = Arena.ofConfined()) {
         MemorySegment mount = arena.allocate(PATH_LENGTH * 2L);
         MemorySegment name = arena.allocate(PATH_LENGTH * 2L);
         boolean found = (int) VOLUME_PATH.invokeExact(text(arena, path.toString()), mount, PATH_LENGTH) != 0
               && (int) VOLUME_NAME.invokeExact(mount, name, PATH_LENGTH) != 0;
         String volume = found ? name.getString(0, StandardCharsets.UTF_16LE) : "";
         return volume.contains("{")
               ? Optional.of(volume.substring(volume.indexOf('{'), volume.indexOf('}') + 1)) : Optional.empty();
      } catch (RuntimeException | Error e) {
         throw e;
      } catch (Throwable e) {
         throw new IOException(e);
      }
   }

   private static OptionalInt number(long root, String key, String value) throws IOException {
      try (Arena arena = Arena.ofConfined()) {
         MemorySegment data = arena.allocate(JAVA_INT);
         MemorySegment size = arena.allocateFrom(JAVA_INT, (int) JAVA_INT.byteSize());
         int status = (int) REGISTRY_VALUE.invokeExact(root, text(arena, key), text(arena, value), READ_DWORD,
               MemorySegment.NULL, data, size);
         return status == 0 ? OptionalInt.of(data.get(JAVA_INT, 0)) : OptionalInt.empty();
      } catch (RuntimeException | Error e) {
         throw e;
      } catch (Throwable e) {
         throw new IOException(e);
      }
   }

   private static MemorySegment text(Arena arena, String value) {
      return arena.allocateFrom(value, StandardCharsets.UTF_16LE);
   }

   private static MethodHandle function(String library, String name, FunctionDescriptor descriptor) {
      MemorySegment address = SymbolLookup.libraryLookup(library, Arena.global()).findOrThrow(name);
      return Linker.nativeLinker().downcallHandle(address, descriptor);
   }
}
