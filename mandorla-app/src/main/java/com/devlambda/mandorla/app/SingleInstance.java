package com.devlambda.mandorla.app;

import java.io.IOException;
import java.io.InputStream;
import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.invoke.MethodHandle;
import java.net.StandardProtocolFamily;
import java.net.UnixDomainSocketAddress;
import java.nio.ByteBuffer;
import java.nio.channels.Channels;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.channels.ServerSocketChannel;
import java.nio.channels.SocketChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Optional;
import java.util.function.Consumer;

import static java.lang.foreign.ValueLayout.JAVA_INT;

/// One copy of the app per settings folder: a copy started later asks the first to show its window, and to open
/// what it was given, and quits. Whoever holds the lock file is the first; it listens on a socket beside it.
final class SingleInstance implements AutoCloseable {

   /// Starts beside any other copy.
   static final SingleInstance NONE = new SingleInstance(null, null, null);

   private static final int ATTEMPTS = 20;
   private static final long PAUSE_MILLIS = 100;
   private static final int ANY_PROCESS = -1;
   private static final int LONGEST_REQUEST = 65536;

   private final FileChannel lock;
   private final Path socket;
   private final ServerSocketChannel server;
   private volatile Consumer<Optional<String>> onRequest = _ -> { };

   private SingleInstance(FileChannel lock, Path socket, ServerSocketChannel server) {
      this.lock = lock;
      this.socket = socket;
      this.server = server;
   }

   /// Empty when another copy has `folder` and was asked to show itself and open `path`.
   static Optional<SingleInstance> claim(Path folder, Optional<String> path) throws IOException {
      Files.createDirectories(folder);
      Path socket = folder.resolve("instance.socket");
      FileChannel lock = FileChannel.open(folder.resolve("instance.lock"), StandardOpenOption.CREATE,
            StandardOpenOption.WRITE);
      if (tryLock(lock) == null) {
         lock.close();
         if (ask(socket, path.orElse(""))) return Optional.empty();
         // The other copy does not answer: better a second window than none.
         return Optional.of(NONE);
      }
      // Left by a copy that did not end normally, as only the holder of the lock creates it.
      Files.deleteIfExists(socket);
      ServerSocketChannel server = ServerSocketChannel.open(StandardProtocolFamily.UNIX);
      try {
         server.bind(UnixDomainSocketAddress.of(socket));
      } catch (IOException _) {
         server.close();
         return Optional.of(new SingleInstance(lock, socket, null));
      }
      SingleInstance instance = new SingleInstance(lock, socket, server);
      Thread.ofPlatform().daemon().name("single-instance").start(instance::listen);
      return Optional.of(instance);
   }

   /// Run on a thread of its own when a later copy asks, with the path it was given.
   void onRequest(Consumer<Optional<String>> action) {
      onRequest = action;
   }

   @Override
   public void close() throws IOException {
      if (server != null) {
         server.close();
         Files.deleteIfExists(socket);
      }
      if (lock != null) lock.close();
   }

   private void listen() {
      while (server.isOpen()) {
         try (SocketChannel channel = server.accept(); InputStream in = Channels.newInputStream(channel)) {
            String path = new String(in.readNBytes(LONGEST_REQUEST), StandardCharsets.UTF_8);
            onRequest.accept(Optional.of(path).filter(p -> !p.isEmpty()));
         } catch (IOException _) {
            // Closed, or one request failed; the loop condition tells which.
         }
      }
   }

   /// Within one process, as in tests, Java throws rather than return no lock.
   private static FileLock tryLock(FileChannel channel) throws IOException {
      try {
         return channel.tryLock();
      } catch (OverlappingFileLockException _) {
         return null;
      }
   }

   /// Retries a little, as the first copy may still be starting.
   private static boolean ask(Path socket, String path) {
      allowToComeForward();
      for (int attempt = 0; attempt < ATTEMPTS; attempt++) {
         try (SocketChannel channel = SocketChannel.open(UnixDomainSocketAddress.of(socket))) {
            ByteBuffer request = ByteBuffer.wrap(path.getBytes(StandardCharsets.UTF_8));
            while (request.hasRemaining()) {
               channel.write(request);
            }
            return true;
         } catch (IOException _) {
            pause();
         }
      }
      return false;
   }

   private static void pause() {
      try {
         Thread.sleep(PAUSE_MILLIS);
      } catch (InterruptedException _) {
         Thread.currentThread().interrupt();
      }
   }

   /// Windows lets only the program that the user started bring a window to the front, which is this one, so it
   /// passes that on.
   private static void allowToComeForward() {
      if (!System.getProperty("os.name").startsWith("Windows")) return;
      try {
         MemorySegment address = SymbolLookup.libraryLookup("user32", Arena.global())
               .findOrThrow("AllowSetForegroundWindow");
         MethodHandle allow = Linker.nativeLinker().downcallHandle(address, FunctionDescriptor.of(JAVA_INT, JAVA_INT));
         int _ = (int) allow.invokeExact(ANY_PROCESS);
      } catch (Throwable _) {
         // The window then only flashes in the taskbar.
      }
   }
}
