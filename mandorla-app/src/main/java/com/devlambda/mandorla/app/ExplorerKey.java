package com.devlambda.mandorla.app;

import com.devlambda.mandorla.core.settings.SystemChoice;

import java.io.IOException;
import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.invoke.MethodHandle;
import java.nio.charset.StandardCharsets;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.Optional;

import static java.lang.foreign.ValueLayout.ADDRESS;
import static java.lang.foreign.ValueLayout.JAVA_INT;
import static java.lang.foreign.ValueLayout.JAVA_LONG;

/// Makes Win+E open `launcher` in place of File Explorer. Win+E runs the command of "This PC", which the user may
/// override in their own part of the registry: that needs no administrator, and other file managers do the same.
/// `packaging/installer.wxi` writes and removes the same values.
final class ExplorerKey implements SystemChoice {

   private static final long CURRENT_USER = 0xFFFFFFFF80000001L;
   private static final String THIS_PC = "Software\\Classes\\CLSID\\{52205fd8-5dfb-447d-801a-d0b52f2e83e1}";
   private static final String SHELL = THIS_PC + "\\shell";
   private static final String VERB = SHELL + "\\opennewwindow";
   private static final String COMMAND = VERB + "\\command";
   private static final int READ_TEXT = 0x2;
   private static final int TEXT = 1;
   private static final int NOT_FOUND = 2;
   private static final int BUFFER = 65536;

   private final Path launcher;

   /// Loaded on first use only, as the library exists on Windows alone and `program` is tested everywhere.
   private static final class Registry {

      private static final MethodHandle GET = function("RegGetValueW",
            FunctionDescriptor.of(JAVA_INT, JAVA_LONG, ADDRESS, ADDRESS, JAVA_INT, ADDRESS, ADDRESS, ADDRESS));
      private static final MethodHandle SET = function("RegSetKeyValueW",
            FunctionDescriptor.of(JAVA_INT, JAVA_LONG, ADDRESS, ADDRESS, JAVA_INT, ADDRESS, JAVA_INT));
      private static final MethodHandle DELETE_TREE = function("RegDeleteTreeW",
            FunctionDescriptor.of(JAVA_INT, JAVA_LONG, ADDRESS));
      private static final MethodHandle DELETE_KEY = function("RegDeleteKeyW",
            FunctionDescriptor.of(JAVA_INT, JAVA_LONG, ADDRESS));

      private Registry() {
      }

      private static MethodHandle function(String name, FunctionDescriptor descriptor) {
         MemorySegment address = SymbolLookup.libraryLookup("advapi32", Arena.global()).findOrThrow(name);
         return Linker.nativeLinker().downcallHandle(address, descriptor);
      }
   }

   ExplorerKey(Path launcher) {
      this.launcher = launcher;
   }

   @Override
   public String name() {
      return "Open with Win+E";
   }

   @Override
   public String explanation() {
      return "Win+E opens Mandorla Commander in place of File Explorer";
   }

   /// Only when it opens this very copy: another file manager may have taken the key since.
   @Override
   public boolean isOn() throws IOException {
      return command().flatMap(ExplorerKey::program).filter(launcher::equals).isPresent();
   }

   @Override
   public void set(boolean on) throws IOException {
      if (on) {
         write(null, "\"" + launcher + "\"");
         // Empty, or Windows would still open Explorer.
         write("DelegateExecute", "");
      } else if (isOn()) {
         removeTree(VERB);
         // Only if nothing else is left in them; the keys of "This PC" itself are elsewhere.
         remove(SHELL);
         remove(THIS_PC);
      }
   }

   private Optional<String> command() throws IOException {
      try (Arena arena = Arena.ofConfined()) {
         MemorySegment data = arena.allocate(BUFFER);
         MemorySegment size = arena.allocateFrom(JAVA_INT, BUFFER);
         int status = (int) Registry.GET.invokeExact(CURRENT_USER, text(arena, COMMAND), MemorySegment.NULL,
               READ_TEXT, MemorySegment.NULL, data, size);
         if (status == NOT_FOUND) return Optional.empty();
         if (status != 0) throw new IOException("Windows reported error " + status);
         return Optional.of(data.getString(0, StandardCharsets.UTF_16LE));
      } catch (IOException | RuntimeException | Error e) {
         throw e;
      } catch (Throwable e) {
         throw new IOException(e);
      }
   }

   /// The program that a command line starts, with or without quotes.
   static Optional<Path> program(String command) {
      String line = command.strip();
      String program;
      if (line.startsWith("\"")) program = line.substring(1, Math.max(1, line.indexOf('"', 1)));
      else program = line.split(" ", 2)[0];
      try {
         return program.isEmpty() ? Optional.empty() : Optional.of(Path.of(program));
      } catch (InvalidPathException _) {
         return Optional.empty();
      }
   }

   private static void write(String name, String value) throws IOException {
      try (Arena arena = Arena.ofConfined()) {
         MemorySegment data = text(arena, value);
         // A variable, as `invokeExact` needs the exact type, which a conditional expression does not have.
         MemorySegment valueName = name == null ? MemorySegment.NULL : text(arena, name);
         int status = (int) Registry.SET.invokeExact(CURRENT_USER, text(arena, COMMAND), valueName, TEXT, data,
               (int) data.byteSize());
         if (status != 0) throw new IOException("Windows reported error " + status);
      } catch (IOException | RuntimeException | Error e) {
         throw e;
      } catch (Throwable e) {
         throw new IOException(e);
      }
   }

   private static void removeTree(String key) throws IOException {
      int status = delete(Registry.DELETE_TREE, key);
      if (status != 0 && status != NOT_FOUND) throw new IOException("Windows reported error " + status);
   }

   /// Fails, harmlessly, while the key holds other keys.
   private static void remove(String key) throws IOException {
      delete(Registry.DELETE_KEY, key);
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

   private static MemorySegment text(Arena arena, String value) {
      return arena.allocateFrom(value, StandardCharsets.UTF_16LE);
   }
}
