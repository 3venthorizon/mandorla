package com.devlambda.mandorla.app;

import java.io.IOException;
import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.invoke.MethodHandle;
import java.nio.charset.StandardCharsets;
import java.util.Optional;

import static java.lang.foreign.ValueLayout.ADDRESS;
import static java.lang.foreign.ValueLayout.JAVA_INT;
import static java.lang.foreign.ValueLayout.JAVA_LONG;

/// Texts in the user's own part of the registry, `HKEY_CURRENT_USER`, which needs no administrator. A value without
/// a name (`null`) is the default one of its key. Exists on Windows only.
final class WindowsRegistry {

   private static final long CURRENT_USER = 0xFFFFFFFF80000001L;
   private static final int READ_TEXT = 0x2;
   private static final int TEXT = 1;
   private static final int NOT_FOUND = 2;
   private static final int BUFFER = 65536;

   private static final MethodHandle GET = function("advapi32", "RegGetValueW",
         FunctionDescriptor.of(JAVA_INT, JAVA_LONG, ADDRESS, ADDRESS, JAVA_INT, ADDRESS, ADDRESS, ADDRESS));
   private static final MethodHandle SET = function("advapi32", "RegSetKeyValueW",
         FunctionDescriptor.of(JAVA_INT, JAVA_LONG, ADDRESS, ADDRESS, JAVA_INT, ADDRESS, JAVA_INT));
   private static final MethodHandle DELETE_VALUE = function("advapi32", "RegDeleteKeyValueW",
         FunctionDescriptor.of(JAVA_INT, JAVA_LONG, ADDRESS, ADDRESS));
   private static final MethodHandle DELETE_TREE = function("advapi32", "RegDeleteTreeW",
         FunctionDescriptor.of(JAVA_INT, JAVA_LONG, ADDRESS));
   private static final MethodHandle DELETE_EMPTY = function("shlwapi", "SHDeleteEmptyKeyW",
         FunctionDescriptor.of(JAVA_INT, JAVA_LONG, ADDRESS));

   private WindowsRegistry() {
   }

   static Optional<String> read(String key, String name) throws IOException {
      try (Arena arena = Arena.ofConfined()) {
         MemorySegment data = arena.allocate(BUFFER);
         MemorySegment size = arena.allocateFrom(JAVA_INT, BUFFER);
         int status = (int) GET.invokeExact(CURRENT_USER, text(arena, key), text(arena, name), READ_TEXT,
               MemorySegment.NULL, data, size);
         if (status == NOT_FOUND) return Optional.empty();
         check(status);
         return Optional.of(data.getString(0, StandardCharsets.UTF_16LE));
      } catch (IOException | RuntimeException | Error e) {
         throw e;
      } catch (Throwable e) {
         throw new IOException(e);
      }
   }

   static void write(String key, String name, String value) throws IOException {
      try (Arena arena = Arena.ofConfined()) {
         MemorySegment data = text(arena, value);
         check((int) SET.invokeExact(CURRENT_USER, text(arena, key), text(arena, name), TEXT, data,
               (int) data.byteSize()));
      } catch (IOException | RuntimeException | Error e) {
         throw e;
      } catch (Throwable e) {
         throw new IOException(e);
      }
   }

   static void removeValue(String key, String name) throws IOException {
      try (Arena arena = Arena.ofConfined()) {
         int status = (int) DELETE_VALUE.invokeExact(CURRENT_USER, text(arena, key), text(arena, name));
         if (status != NOT_FOUND) check(status);
      } catch (IOException | RuntimeException | Error e) {
         throw e;
      } catch (Throwable e) {
         throw new IOException(e);
      }
   }

   static void removeTree(String key) throws IOException {
      int status = delete(DELETE_TREE, key);
      if (status != NOT_FOUND) check(status);
   }

   /// Leaves a key that holds values or other keys as it is.
   static void removeIfEmpty(String key) throws IOException {
      delete(DELETE_EMPTY, key);
   }

   private static int delete(MethodHandle delete, String key) throws IOException {
      try (Arena arena = Arena.ofConfined()) {
         return (int) delete.invokeExact(CURRENT_USER, text(arena, key));
      } catch (RuntimeException | Error e) {
         throw e;
      } catch (Throwable e) {
         throw new IOException(e);
      }
   }

   private static void check(int status) throws IOException {
      if (status != 0) throw new IOException("Windows reported error " + status);
   }

   private static MemorySegment text(Arena arena, String value) {
      return value == null ? MemorySegment.NULL : arena.allocateFrom(value, StandardCharsets.UTF_16LE);
   }

   private static MethodHandle function(String library, String name, FunctionDescriptor descriptor) {
      MemorySegment address = SymbolLookup.libraryLookup(library, Arena.global()).findOrThrow(name);
      return Linker.nativeLinker().downcallHandle(address, descriptor);
   }
}
