package com.devlambda.mandorla.app;

import java.io.IOException;
import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemoryLayout;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.StructLayout;
import java.lang.foreign.SymbolLookup;
import java.lang.invoke.MethodHandle;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;

import static java.lang.foreign.ValueLayout.ADDRESS;
import static java.lang.foreign.ValueLayout.JAVA_INT;

/// Opens a file the way Explorer does: with its default program, or by running it, including the warnings for
/// downloaded programs. Unlike `java.awt.Desktop` it starts programs in their own folder.
final class WindowsShell {

   /// `SHELLEXECUTEINFOW` on 64-bit Windows, and where its fields are.
   private static final int INFO_SIZE = 112;
   private static final int MASK = 4;
   private static final int VERB = 16;
   private static final int FILE = 24;
   private static final int DIRECTORY = 40;
   private static final int SHOW = 48;

   private static final int WAIT_UNTIL_STARTED = 0x100;
   private static final int NO_ERROR_WINDOWS = 0x400;
   private static final int SHOW_NORMAL = 1;
   private static final int SINGLE_THREADED = 0x2 | 0x4;

   private static final int FILE_NOT_FOUND = 2;
   private static final int PATH_NOT_FOUND = 3;
   private static final int ACCESS_DENIED = 5;
   private static final int NOT_A_PROGRAM = 193;
   private static final int NO_DEFAULT_PROGRAM = 1155;
   private static final int CANCELLED_BY_USER = 1223;

   private static final StructLayout CALL_STATE = Linker.Option.captureStateLayout();
   private static final MethodHandle EXECUTE = function("shell32", "ShellExecuteExW",
         FunctionDescriptor.of(JAVA_INT, ADDRESS), Linker.Option.captureCallState("GetLastError"));
   private static final MethodHandle INITIALIZE = function("ole32", "CoInitializeEx",
         FunctionDescriptor.of(JAVA_INT, ADDRESS, JAVA_INT));
   private static final MethodHandle UNINITIALIZE = function("ole32", "CoUninitialize", FunctionDescriptor.ofVoid());

   private static final MethodHandle NOTIFY = function("shell32", "SHChangeNotify",
         FunctionDescriptor.ofVoid(JAVA_INT, JAVA_INT, ADDRESS, ADDRESS));
   private static final int ASSOCIATIONS_CHANGED = 0x08000000;

   private WindowsShell() {
   }

   /// Tells Explorer to read again which program opens what.
   static void associationsChanged() throws IOException {
      try {
         NOTIFY.invokeExact(ASSOCIATIONS_CHANGED, 0, MemorySegment.NULL, MemorySegment.NULL);
      } catch (RuntimeException | Error e) {
         throw e;
      } catch (Throwable e) {
         throw new IOException(e);
      }
   }

   /// Returns once the program has started. The shell needs a real thread that is set up for it.
   static void open(Path file) throws IOException {
      CompletableFuture<Integer> result = new CompletableFuture<>();
      Thread.ofPlatform().daemon().name("open").start(() -> openOnShellThread(file, result));
      try {
         check(result.get(), file);
      } catch (InterruptedException e) {
         Thread.currentThread().interrupt();
      } catch (ExecutionException e) {
         throw new IOException(e.getCause());
      }
   }

   private static void check(int error, Path file) throws IOException {
      switch (error) {
         case 0, CANCELLED_BY_USER -> { }
         case FILE_NOT_FOUND, PATH_NOT_FOUND -> throw new IOException(file.getFileName() + " no longer exists");
         case ACCESS_DENIED -> throw new IOException("Access denied");
         case NOT_A_PROGRAM -> throw new IOException("This is not a program that Windows can run");
         default -> throw new IOException("Windows reported error " + error);
      }
   }

   private static void openOnShellThread(Path file, CompletableFuture<Integer> result) {
      try {
         boolean initialized = (int) INITIALIZE.invokeExact(MemorySegment.NULL, SINGLE_THREADED) >= 0;
         try {
            int error = execute(file, null);
            // Lets the user choose a program, as Explorer does.
            result.complete(error == NO_DEFAULT_PROGRAM ? execute(file, "openas") : error);
         } finally {
            if (initialized) UNINITIALIZE.invokeExact();
         }
      } catch (Throwable e) {
         result.completeExceptionally(e);
      }
   }

   /// The Windows error, or 0. Without a `verb` it does what a double-click in Explorer does.
   private static int execute(Path file, String verb) throws Throwable {
      try (Arena arena = Arena.ofConfined()) {
         MemorySegment info = arena.allocate(INFO_SIZE, ADDRESS.byteAlignment());
         info.set(JAVA_INT, 0, INFO_SIZE);
         info.set(JAVA_INT, MASK, WAIT_UNTIL_STARTED | NO_ERROR_WINDOWS);
         info.set(ADDRESS, VERB, verb == null ? MemorySegment.NULL : text(arena, verb));
         info.set(ADDRESS, FILE, text(arena, file.toString()));
         info.set(ADDRESS, DIRECTORY, text(arena, file.getParent().toString()));
         info.set(JAVA_INT, SHOW, SHOW_NORMAL);
         MemorySegment state = arena.allocate(CALL_STATE);
         boolean started = (int) EXECUTE.invokeExact(state, info) != 0;
         if (started) return 0;
         return state.get(JAVA_INT, CALL_STATE.byteOffset(MemoryLayout.PathElement.groupElement("GetLastError")));
      }
   }

   private static MemorySegment text(Arena arena, String value) {
      return arena.allocateFrom(value, StandardCharsets.UTF_16LE);
   }

   private static MethodHandle function(String library, String name, FunctionDescriptor descriptor,
         Linker.Option... options) {
      MemorySegment address = SymbolLookup.libraryLookup(library, Arena.global()).findOrThrow(name);
      return Linker.nativeLinker().downcallHandle(address, descriptor, options);
   }
}
