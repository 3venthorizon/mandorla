package com.devlambda.mandorla.ftp;

import com.devlambda.mandorla.core.server.Server;
import com.devlambda.mandorla.ftp.FtpClient.LineBreakException;
import org.apache.commons.net.ftp.FTPReply;

import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.io.OutputStream;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.nio.file.AccessDeniedException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.FileSystemException;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.LongConsumer;
import java.util.regex.Pattern;
import javax.net.ssl.SSLException;
import javax.net.ssl.SSLSocket;

/// The connections to one server, made again when they were lost. As each can do only one thing at a time, there are
/// several, but no more than the server allows. Can be used by several threads at once.
final class FtpConnection {

   private static final int MOST_CLIENTS = 4;
   private static final Duration ANSWER_TIMEOUT = Duration.ofSeconds(30);
   /// How long to wait for the server to say how a transfer went that we broke off.
   private static final Duration BREAK_OFF_TIMEOUT = Duration.ofSeconds(3);
   /// Servers hang up after a few minutes without a word.
   private static final Duration FRESH = Duration.ofSeconds(10);
   /// Long enough that a job with many files does not wait for each of them when the server is gone.
   private static final Duration RETRY_AFTER = Duration.ofSeconds(5);
   /// A server that allows one connection takes a moment to notice that the last one ended.
   private static final int ATTEMPTS = 4;
   private static final long BETWEEN_ATTEMPTS = 250;

   private static final Pattern MISSING =
         Pattern.compile("no such|not found|cannot find|can't find|does ?n[o']t exist|doesn't exist");
   private static final Pattern DENIED = Pattern.compile("denied|not permitted|not allowed|permission|privilege");
   private static final Pattern TAKEN = Pattern.compile("already exists|file exists");

   private final Server server;
   private final Certificates certificates;
   private final Deque<Idle> idle = new ArrayDeque<>();
   /// With the thread that works with it.
   private final Map<FtpClient, Thread> taken = new HashMap<>();
   private int making;
   private int limit = MOST_CLIENTS;
   private String password;
   private boolean openly;
   private long failedAt;
   private boolean failed;

   FtpConnection(Server server, Certificates certificates) {
      this.server = server;
      this.certificates = certificates;
   }

   /// Whether the user agreed to go on without encryption.
   synchronized boolean openly() {
      return openly;
   }

   synchronized void allowOpenly() {
      openly = true;
   }

   /// A client that is not signed in. Fails with a `CertificateProblem` before anything is sent to a server that is
   /// not known.
   FtpClient reach() throws IOException {
      FtpClient client = new FtpClient(server, certificates.check(server));
      try {
         for (int attempt = 1; !connected(client, attempt == ATTEMPTS); attempt++) {
            pause();
            client = new FtpClient(server, certificates.check(server));
         }
         return client;
      } catch (CertificateProblem e) {
         drop(client);
         throw e;
      } catch (IOException e) {
         drop(client);
         throw new IOException(reason(e), e);
      }
   }

   /// False if the server has too many connections and it is worth to try again.
   private static boolean connected(FtpClient client, boolean last) throws IOException {
      try {
         client.connect();
         return true;
      } catch (IOException e) {
         drop(client);
         if (client.getReplyCode() != FTPReply.SERVICE_NOT_AVAILABLE) throw e;
         if (last) throw new IOException(client.reason(), e);
         return false;
      }
   }

   private static void pause() throws IOException {
      try {
         Thread.sleep(BETWEEN_ATTEMPTS);
      } catch (InterruptedException e) {
         Thread.currentThread().interrupt();
         throw new InterruptedIOException();
      }
   }

   /// From now on, the password is used for further connections. The client is signed in with it.
   synchronized void start(FtpClient client, String accepted) {
      stop();
      password = accepted;
      limit = MOST_CLIENTS;
      failed = false;
      idle.push(new Idle(client, System.nanoTime()));
   }

   /// Whether it is signed in and the server still answers, if need be after signing in again.
   boolean isUsable() {
      if (!hasPassword()) return false;
      try {
         release(take(), true);
         return true;
      } catch (IOException e) {
         return false;
      }
   }

   private synchronized boolean hasPassword() {
      return password != null;
   }

   synchronized boolean isOpen() {
      return password != null && !(idle.isEmpty() && taken.isEmpty());
   }

   /// Signing in again needs the password, which is forgotten.
   synchronized void close() {
      password = null;
      stop();
   }

   private void stop() {
      idle.forEach(i -> drop(i.client()));
      idle.clear();
      taken.keySet().forEach(FtpConnection::drop);
      taken.clear();
      notifyAll();
   }

   /// Exceptions are those that NIO prescribes for `path`. A request must not start another one, which would need a
   /// connection of its own.
   <T> T request(Path path, Request<T> request) throws IOException {
      FtpClient client = take();
      boolean keep = false;
      try {
         T result = request.run(client);
         keep = true;
         return result;
      } catch (FileSystemException e) {
         keep = true;
         throw e;
      } catch (LineBreakException e) {
         keep = true;
         throw new RefusedException(path.toString(), e.getMessage());
      } catch (IOException e) {
         throw lost(e);
      } finally {
         release(client, keep);
      }
   }

   InputStream read(Path path) throws IOException {
      FtpClient client = take();
      return new Reading(client, path, transfer(client, "RETR", path));
   }

   /// `stored` gets the size once the server has confirmed that the file arrived.
   OutputStream write(Path path, boolean append, LongConsumer stored) throws IOException {
      FtpClient client = take();
      return new Writing(client, path, transfer(client, append ? "APPE" : "STOR", path), stored);
   }

   private Socket transfer(FtpClient client, String command, Path path) throws IOException {
      boolean keep = false;
      Socket socket = null;
      try {
         socket = client.open(command, path.toString());
         if (socket == null) {
            keep = true;
            throw refusal(client, path);
         }
         return socket;
      } catch (LineBreakException e) {
         keep = true;
         throw new RefusedException(path.toString(), e.getMessage());
      } catch (FileSystemException e) {
         throw e;
      } catch (IOException e) {
         throw lost(e);
      } finally {
         if (socket == null) release(client, keep);
      }
   }

   /// What the last answer means. FTP has one number for nearly every problem, so the text has to tell.
   static FileSystemException refusal(FtpClient client, Path path) {
      String file = path.toString();
      String reason = client.reason();
      String text = reason.toLowerCase(Locale.ROOT);
      if (MISSING.matcher(text).find()) return new NoSuchFileException(file);
      if (TAKEN.matcher(text).find()) return new FileAlreadyExistsException(file);
      if (DENIED.matcher(text).find()) return new AccessDeniedException(file);
      return new RefusedException(file, reason);
   }

   private FtpClient take() throws IOException {
      while (true) {
         Idle found = reserve();
         if (found == null) {
            FtpClient made = make();
            if (made != null) return made;
         } else if (isAlive(found)) {
            return found.client();
         } else {
            release(found.client(), false);
         }
      }
   }

   private static boolean isAlive(Idle found) {
      if (System.nanoTime() - found.since() < FRESH.toNanos()) return true;
      try {
         return found.client().sendNoOp();
      } catch (IOException e) {
         return false;
      }
   }

   /// Null if there is room for another client, which then has to be made.
   private synchronized Idle reserve() throws IOException {
      long end = System.nanoTime() + ANSWER_TIMEOUT.toNanos();
      while (true) {
         if (password == null) throw new IOException("Not connected to " + server.host());
         Idle found = idle.poll();
         if (found != null) {
            taken.put(found.client(), Thread.currentThread());
            return found;
         }
         if (taken.size() + making < limit) {
            making++;
            return null;
         }
         if (making == 0 && Set.of(Thread.currentThread()).containsAll(taken.values())) {
            throw new IOException("The server allows only " + limit + (limit == 1 ? " connection" : " connections")
                  + " at a time, which is not enough for this");
         }
         long left = Duration.ofNanos(end - System.nanoTime()).toMillis();
         if (left <= 0) throw new IOException("The server is busy");
         await(left);
      }
   }

   private void await(long milliseconds) throws IOException {
      try {
         wait(milliseconds);
      } catch (InterruptedException e) {
         Thread.currentThread().interrupt();
         throw new InterruptedIOException();
      }
   }

   /// Null if the server does not want more connections than there are. The caller then waits for one of them.
   private FtpClient make() throws IOException {
      FtpClient client = null;
      String secret = passwordUnlessGone();
      try {
         client = reach();
         if (!client.encrypted() && !openly()) throw new IOException("The server no longer offers encryption");
         client.signIn(secret);
         return made(client);
      } catch (CertificateProblem e) {
         drop(client);
         notMade(false);
         throw e;
      } catch (IOException e) {
         drop(client);
         if (notMade(true)) return null;
         throw lost(e);
      } catch (RuntimeException e) {
         drop(client);
         notMade(false);
         throw e;
      }
   }

   private synchronized String passwordUnlessGone() throws IOException {
      if (password != null && !(failed && System.nanoTime() - failedAt < RETRY_AFTER.toNanos())) return password;
      making--;
      notifyAll();
      throw password == null ? new IOException("Not connected to " + server.host()) : lost(null);
   }

   private synchronized FtpClient made(FtpClient client) throws IOException {
      making--;
      failed = false;
      if (password == null) {
         drop(client);
         throw new IOException("Not connected to " + server.host());
      }
      taken.put(client, Thread.currentThread());
      return client;
   }

   /// Whether it can do with the others. Servers have no common way to say that these are the most they allow.
   private synchronized boolean notMade(boolean limits) {
      making--;
      boolean others = limits && !taken.isEmpty();
      if (others) {
         limit = taken.size();
      } else {
         failed = true;
         failedAt = System.nanoTime();
      }
      notifyAll();
      return others;
   }

   private synchronized void release(FtpClient client, boolean keep) {
      // Not there if the connection was closed meanwhile.
      boolean ours = taken.remove(client) != null;
      if (ours && keep) idle.push(new Idle(client, System.nanoTime()));
      else drop(client);
      notifyAll();
   }

   static void drop(FtpClient client) {
      if (client == null) return;
      try {
         client.disconnect();
      } catch (IOException e) {
         return;
      }
   }

   private IOException lost(IOException cause) {
      if (cause instanceof SSLException) {
         return new IOException("The encrypted connection to " + server.host() + " failed: " + cause.getMessage(),
               cause);
      }
      return new IOException("The connection to " + server.host() + " was lost", cause);
   }

   private static String reason(IOException e) {
      return switch (e) {
         case UnknownHostException _ -> "There is no computer with this name";
         case SocketTimeoutException _ -> "It does not answer";
         default -> e.getMessage() == null ? e.toString() : e.getMessage().strip();
      };
   }

   @FunctionalInterface
   interface Request<T> {

      T run(FtpClient client) throws IOException;
   }

   private record Idle(FtpClient client, long since) {
   }

   private final class Reading extends InputStream {

      private final FtpClient client;
      private final Path path;
      private final Socket socket;
      private final InputStream in;
      private boolean ended;
      private boolean closed;

      Reading(FtpClient client, Path path, Socket socket) throws IOException {
         this.client = client;
         this.path = path;
         this.socket = socket;
         this.in = socket.getInputStream();
      }

      @Override
      public int read() throws IOException {
         byte[] one = new byte[1];
         return read(one, 0, 1) < 0 ? -1 : one[0] & 0xFF;
      }

      @Override
      public int read(byte[] buffer, int offset, int length) throws IOException {
         if (closed) throw new IOException("Closed");
         if (ended) return -1;
         int read;
         try {
            read = in.read(buffer, offset, length);
         } catch (IOException e) {
            throw broken(e);
         }
         if (read < 0) end();
         return read;
      }

      /// A connection that broke off looks like the end of the file. Only the server knows the difference.
      private void end() throws IOException {
         boolean complete;
         try {
            socket.close();
            complete = client.completePendingCommand();
         } catch (IOException e) {
            throw broken(e);
         }
         ended = true;
         if (!complete) {
            FileSystemException refusal = refusal(client, path);
            close();
            throw refusal;
         }
      }

      private IOException broken(IOException e) {
         closed = true;
         closeQuietly(socket);
         release(client, false);
         return lost(e);
      }

      @Override
      public void close() {
         if (closed) return;
         closed = true;
         if (ended) {
            release(client, true);
            return;
         }
         closeQuietly(socket);
         release(client, answered());
      }

      /// The server notices that nobody reads any more, and says so. After that the client can be used again.
      private boolean answered() {
         try {
            client.setSoTimeout((int) BREAK_OFF_TIMEOUT.toMillis());
            client.completePendingCommand();
            client.setSoTimeout((int) ANSWER_TIMEOUT.toMillis());
            return true;
         } catch (IOException e) {
            return false;
         }
      }
   }

   private final class Writing extends OutputStream {

      private final FtpClient client;
      private final Path path;
      private final Socket socket;
      private final OutputStream out;
      private final LongConsumer stored;
      private long size;
      private boolean closed;

      Writing(FtpClient client, Path path, Socket socket, LongConsumer stored) throws IOException {
         this.client = client;
         this.path = path;
         this.socket = socket;
         this.out = socket.getOutputStream();
         this.stored = stored;
      }

      @Override
      public void write(int b) throws IOException {
         write(new byte[] {(byte) b}, 0, 1);
      }

      @Override
      public void write(byte[] buffer, int offset, int length) throws IOException {
         if (closed) throw new IOException("Closed");
         try {
            out.write(buffer, offset, length);
            size += length;
         } catch (IOException e) {
            closed = true;
            closeQuietly(socket);
            throw whyStopped(e);
         }
      }

      /// A server that takes no more, as its disk is full, says why.
      private IOException whyStopped(IOException e) {
         boolean told = false;
         try {
            client.setSoTimeout((int) BREAK_OFF_TIMEOUT.toMillis());
            told = !client.completePendingCommand();
            client.setSoTimeout((int) ANSWER_TIMEOUT.toMillis());
         } catch (IOException unanswered) {
            e.addSuppressed(unanswered);
         }
         IOException reason = told ? refusal(client, path) : lost(e);
         release(client, told);
         return reason;
      }

      /// Only the last answer tells whether the file arrived.
      @Override
      public void close() throws IOException {
         if (closed) return;
         closed = true;
         boolean complete;
         try {
            finish();
            complete = client.completePendingCommand();
         } catch (IOException e) {
            closeQuietly(socket);
            release(client, false);
            throw lost(e);
         }
         FileSystemException refusal = complete ? null : refusal(client, path);
         release(client, true);
         if (refusal != null) throw refusal;
         stored.accept(size);
      }

      /// With TLS, a server takes the file for broken off if the connection ends without a farewell. Closing at once
      /// could cut that off, so this waits until the server has closed its side.
      private void finish() throws IOException {
         out.flush();
         socket.shutdownOutput();
         if (socket instanceof SSLSocket) {
            socket.setSoTimeout((int) BREAK_OFF_TIMEOUT.toMillis());
            drain();
         }
         socket.close();
      }

      private void drain() {
         try {
            byte[] ignored = new byte[1024];
            InputStream in = socket.getInputStream();
            int read = 0;
            while (read >= 0) {
               read = in.read(ignored);
            }
         } catch (IOException e) {
            // Many servers do not say farewell. The answer to the command counts.
            return;
         }
      }
   }

   private static void closeQuietly(Socket socket) {
      try {
         socket.close();
      } catch (IOException e) {
         return;
      }
   }

   /// The lines of a listing of the folder that the client is in, which is `path`.
   static List<String> lines(FtpClient client, String command, String argument, Path path) throws IOException {
      Socket socket = client.open(command, argument);
      if (socket == null) throw refusal(client, path);
      String text;
      try (socket) {
         text = new String(socket.getInputStream().readAllBytes(), client.getControlEncoding());
      }
      if (!client.completePendingCommand()) throw refusal(client, path);
      return text.lines()
            .toList();
   }
}
