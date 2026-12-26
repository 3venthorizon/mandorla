package com.devlambda.mandorla.app;

import com.devlambda.mandorla.core.server.Passwords;
import com.devlambda.mandorla.core.server.Server;

import java.io.IOException;
import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemoryLayout;
import java.lang.foreign.MemoryLayout.PathElement;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.StructLayout;
import java.lang.foreign.SymbolLookup;
import java.lang.invoke.MethodHandle;
import java.nio.charset.StandardCharsets;
import java.util.Optional;

import static java.lang.foreign.ValueLayout.ADDRESS;
import static java.lang.foreign.ValueLayout.JAVA_BYTE;
import static java.lang.foreign.ValueLayout.JAVA_INT;

/// The Credential Manager of Windows, which encrypts them for the user. They are listed there under "Windows
/// Credentials", each with the address of the server.
final class WindowsPasswords implements Passwords {

   private static final int GENERIC = 1;
   private static final int THIS_COMPUTER = 2;
   private static final int NOT_FOUND = 1168;
   private static final int MOST_BYTES = 2560;

   private static final StructLayout CREDENTIAL = MemoryLayout.structLayout(JAVA_INT.withName("flags"),
         JAVA_INT.withName("type"), ADDRESS.withName("target"), ADDRESS.withName("comment"),
         MemoryLayout.sequenceLayout(2, JAVA_INT).withName("written"), JAVA_INT.withName("size"),
         MemoryLayout.paddingLayout(4), ADDRESS.withName("secret"), JAVA_INT.withName("kept"),
         JAVA_INT.withName("attributeCount"), ADDRESS.withName("attributes"), ADDRESS.withName("alias"),
         ADDRESS.withName("user"));
   private static final StructLayout STATE = Linker.Option.captureStateLayout();

   private static final MethodHandle WRITE = function("CredWriteW",
         FunctionDescriptor.of(JAVA_INT, ADDRESS, JAVA_INT));
   private static final MethodHandle READ = function("CredReadW",
         FunctionDescriptor.of(JAVA_INT, ADDRESS, JAVA_INT, JAVA_INT, ADDRESS));
   private static final MethodHandle DELETE = function("CredDeleteW",
         FunctionDescriptor.of(JAVA_INT, ADDRESS, JAVA_INT, JAVA_INT));
   private static final MethodHandle FREE = function("CredFree", FunctionDescriptor.ofVoid(ADDRESS));

   private final String prefix;

   WindowsPasswords() {
      this("Mandorla Commander: ");
   }

   /// `prefix` starts the names under which they are listed.
   WindowsPasswords(String prefix) {
      this.prefix = prefix;
   }

   @Override
   public boolean available() {
      return true;
   }

   @Override
   public Optional<String> find(Server server) {
      try (Arena arena = Arena.ofConfined()) {
         MemorySegment result = arena.allocate(ADDRESS);
         MemorySegment state = arena.allocate(STATE);
         if ((int) READ.invokeExact(state, target(arena, server), GENERIC, 0, result) == 0) return Optional.empty();
         MemorySegment found = result.get(ADDRESS, 0);
         try {
            return Optional.of(secret(found.reinterpret(CREDENTIAL.byteSize())));
         } finally {
            FREE.invokeExact(state, found);
         }
      } catch (RuntimeException | Error e) {
         throw e;
      } catch (Throwable e) {
         throw new IllegalStateException(e);
      }
   }

   private static String secret(MemorySegment credential) {
      int size = credential.get(JAVA_INT, offset("size"));
      if (size == 0) return "";
      byte[] bytes = credential.get(ADDRESS, offset("secret")).reinterpret(size).toArray(JAVA_BYTE);
      return new String(bytes, StandardCharsets.UTF_16LE);
   }

   @Override
   public void save(Server server, String password) throws IOException {
      byte[] bytes = password.getBytes(StandardCharsets.UTF_16LE);
      if (bytes.length > MOST_BYTES) throw new IOException("It is too long for Windows");
      try (Arena arena = Arena.ofConfined()) {
         MemorySegment secret = arena.allocateFrom(JAVA_BYTE, bytes);
         MemorySegment credential = arena.allocate(CREDENTIAL);
         credential.set(JAVA_INT, offset("type"), GENERIC);
         credential.set(ADDRESS, offset("target"), target(arena, server));
         credential.set(JAVA_INT, offset("size"), bytes.length);
         credential.set(ADDRESS, offset("secret"), secret);
         credential.set(JAVA_INT, offset("kept"), THIS_COMPUTER);
         credential.set(ADDRESS, offset("user"), text(arena, server.user()));
         MemorySegment state = arena.allocate(STATE);
         boolean done = (int) WRITE.invokeExact(state, credential, 0) != 0;
         secret.fill((byte) 0);
         if (!done) throw new IOException("Windows refused, with error " + error(state));
      } catch (IOException | RuntimeException | Error e) {
         throw e;
      } catch (Throwable e) {
         throw new IOException(e);
      }
   }

   @Override
   public void forget(Server server) throws IOException {
      try (Arena arena = Arena.ofConfined()) {
         MemorySegment state = arena.allocate(STATE);
         boolean done = (int) DELETE.invokeExact(state, target(arena, server), GENERIC, 0) != 0;
         if (!done && error(state) != NOT_FOUND) {
            throw new IOException("Windows refused, with error " + error(state));
         }
      } catch (IOException | RuntimeException | Error e) {
         throw e;
      } catch (Throwable e) {
         throw new IOException(e);
      }
   }

   private static int error(MemorySegment state) {
      return state.get(JAVA_INT, STATE.byteOffset(PathElement.groupElement("GetLastError")));
   }

   private static long offset(String field) {
      return CREDENTIAL.byteOffset(PathElement.groupElement(field));
   }

   private MemorySegment target(Arena arena, Server server) {
      return text(arena, prefix + server);
   }

   private static MemorySegment text(Arena arena, String value) {
      return arena.allocateFrom(value, StandardCharsets.UTF_16LE);
   }

   private static MethodHandle function(String name, FunctionDescriptor descriptor) {
      MemorySegment address = SymbolLookup.libraryLookup("advapi32", Arena.global()).findOrThrow(name);
      return Linker.nativeLinker().downcallHandle(address, descriptor,
            Linker.Option.captureCallState("GetLastError"));
   }
}
