package com.devlambda.mandorla.app;

import java.lang.foreign.AddressLayout;
import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemoryLayout;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.invoke.MethodHandle;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static java.lang.foreign.ValueLayout.ADDRESS;
import static java.lang.foreign.ValueLayout.JAVA_BYTE;
import static java.lang.foreign.ValueLayout.JAVA_INT;

/// Java gets its arguments in the code page of Windows, where a folder named in another script turns into question
/// marks. This reads them from Windows as they were given.
final class WindowsArguments {

   private static final AddressLayout TEXT = ADDRESS.withTargetLayout(
         MemoryLayout.sequenceLayout(65536, JAVA_BYTE));

   private WindowsArguments() {
   }

   /// `args` as they were given, or `args` itself on other systems and when Windows does not tell.
   static String[] original(String[] args) {
      if (args.length == 0 || !System.getProperty("os.name").startsWith("Windows")) return args;
      try {
         List<String> all = split(commandLine());
         // The ones before are the program and, when `launch.cmd` started it, the options for Java.
         int first = all.size() - args.length;
         return first < 1 ? args : all.subList(first, all.size()).toArray(String[]::new);
      } catch (Throwable _) {
         return args;
      }
   }

   private static MemorySegment commandLine() throws Throwable {
      MethodHandle get = function("kernel32", "GetCommandLineW", FunctionDescriptor.of(ADDRESS));
      return (MemorySegment) get.invokeExact();
   }

   static List<String> split(MemorySegment commandLine) throws Throwable {
      MethodHandle split = function("shell32", "CommandLineToArgvW", FunctionDescriptor.of(ADDRESS, ADDRESS, ADDRESS));
      MethodHandle free = function("kernel32", "LocalFree", FunctionDescriptor.of(ADDRESS, ADDRESS));
      try (Arena arena = Arena.ofConfined()) {
         MemorySegment count = arena.allocate(JAVA_INT);
         MemorySegment found = (MemorySegment) split.invokeExact(commandLine, count);
         if (found.equals(MemorySegment.NULL)) return List.of();
         int size = count.get(JAVA_INT, 0);
         MemorySegment texts = found.reinterpret(size * ADDRESS.byteSize());
         List<String> result = new ArrayList<>();
         for (int i = 0; i < size; i++) {
            result.add(texts.getAtIndex(TEXT, i).getString(0, StandardCharsets.UTF_16LE));
         }
         MemorySegment _ = (MemorySegment) free.invokeExact(found);
         return result;
      }
   }

   private static MethodHandle function(String library, String name, FunctionDescriptor descriptor) {
      MemorySegment address = SymbolLookup.libraryLookup(library, Arena.global()).findOrThrow(name);
      return Linker.nativeLinker().downcallHandle(address, descriptor);
   }
}
