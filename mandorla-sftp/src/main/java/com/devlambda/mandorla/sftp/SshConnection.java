package com.devlambda.mandorla.sftp;

import com.devlambda.mandorla.core.server.Server;
import org.apache.sshd.client.SshClient;
import org.apache.sshd.client.channel.ChannelExec;
import org.apache.sshd.client.channel.ClientChannelEvent;
import org.apache.sshd.client.config.hosts.HostConfigEntryResolver;
import org.apache.sshd.client.session.ClientSession;
import org.apache.sshd.client.session.ClientSession.ClientSessionEvent;
import org.apache.sshd.common.SshConstants;
import org.apache.sshd.common.SshException;
import org.apache.sshd.common.config.keys.KeyUtils;
import org.apache.sshd.common.keyprovider.KeyIdentityProvider;
import org.apache.sshd.core.CoreModuleProperties;
import org.apache.sshd.sftp.client.SftpClient;
import org.apache.sshd.sftp.client.SftpClient.OpenMode;
import org.apache.sshd.sftp.client.SftpClientFactory;
import org.apache.sshd.sftp.common.SftpConstants;
import org.apache.sshd.sftp.common.SftpException;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.net.UnknownHostException;
import java.nio.channels.UnresolvedAddressException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AccessDeniedException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.security.PublicKey;
import java.time.Duration;
import java.util.Deque;
import java.util.EnumSet;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/// The connection to one server, made again when it was lost. Can be used by several threads at once.
final class SshConnection {

   /// OpenSSH allows 10 at a time, of which commands need one.
   private static final int MOST_CHANNELS = 8;
   private static final String SHUT_OUT =
         "It ended the connection. After failed attempts, some servers do this for a while";
   private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(15);
   private static final Duration ANSWER_TIMEOUT = Duration.ofSeconds(30);
   private static final Duration HEARTBEAT = Duration.ofSeconds(15);
   /// Long enough that a job with many files does not wait for each of them when the server is gone.
   private static final Duration RETRY_AFTER = Duration.ofSeconds(5);

   private final Server server;
   private final HostKeys hostKeys;
   private final Semaphore channels = new Semaphore(MOST_CHANNELS, true);
   private final Deque<SftpClient> idle = new ConcurrentLinkedDeque<>();
   private SshClient client;
   private volatile ClientSession session;
   private volatile PublicKey hostKey;
   private Credentials credentials;
   private long failedAt;
   private boolean failed;

   SshConnection(Server server, HostKeys hostKeys) {
      this.server = server;
      this.hostKeys = hostKeys;
   }

   boolean isOpen() {
      ClientSession current = session;
      return current != null && current.isOpen() && current.isAuthenticated();
   }

   /// Fails with a `ServerKeyException` before anything is sent to a server that is not known, and with a
   /// `SignInRefusedException` if the credentials are wrong. Others can then be tried on the same connection, as
   /// OpenSSH shuts out for a while who comes back too often without signing in.
   synchronized void open(Credentials with) throws IOException {
      boolean done = false;
      try {
         if (session == null || !session.isOpen() || session.isAuthenticated()) {
            stop();
            connect();
         }
         signIn(with);
         credentials = with;
         failed = false;
         done = true;
      } catch (SignInRefusedException e) {
         done = true;
         throw e;
      } finally {
         if (!done) stop();
      }
   }

   private void connect() throws IOException {
      client = SshClient.setUpDefaultClient();
      client.setHostConfigEntryResolver(HostConfigEntryResolver.EMPTY);
      client.setKeyIdentityProvider(KeyIdentityProvider.EMPTY_KEYS_PROVIDER);
      client.setSignatureFactories(hostKeys.inOrderFor(server, client.getSignatureFactories()));
      CoreModuleProperties.HEARTBEAT_INTERVAL.set(client, HEARTBEAT);
      CoreModuleProperties.HEARTBEAT_NO_REPLY_MAX.set(client, 2);
      CoreModuleProperties.IDLE_TIMEOUT.set(client, Duration.ZERO);
      CoreModuleProperties.NIO2_READ_TIMEOUT.set(client, Duration.ZERO);
      KeyCheck check = new KeyCheck();
      client.setServerKeyVerifier((s, address, key) -> check.accepts(key));
      client.start();
      try {
         ClientSession opened = client.connect(server.user(), server.host(), server.port()).verify(CONNECT_TIMEOUT)
               .getSession();
         session = opened;
         Set<ClientSessionEvent> events = opened.waitFor(EnumSet.of(ClientSessionEvent.WAIT_AUTH,
               ClientSessionEvent.CLOSED), CONNECT_TIMEOUT);
         if (check.problem == null && !events.contains(ClientSessionEvent.WAIT_AUTH)) {
            throw new IOException(opened.isOpen() ? "It does not answer" : SHUT_OUT);
         }
      } catch (IOException | RuntimeException e) {
         throw check.problem == null ? new IOException(reason(e), e) : check.problem;
      }
      if (check.problem != null) throw check.problem;
   }

   private void signIn(Credentials with) throws IOException {
      ClientSession current = session;
      try {
         with.keys().forEach(current::addPublicKeyIdentity);
         with.password().ifPresent(current::addPasswordIdentity);
         current.auth().verify(ANSWER_TIMEOUT);
      } catch (IOException | RuntimeException e) {
         if (isRefusal(e)) throw new SignInRefusedException(e);
         throw new IOException(current.isOpen() ? reason(e) : SHUT_OUT, e);
      } finally {
         // So that the next attempt does not start with the same again.
         with.keys().forEach(current::removePublicKeyIdentity);
         with.password().ifPresent(current::removePasswordIdentity);
      }
   }

   private static boolean isRefusal(Exception e) {
      return e instanceof SshException ssh
            && (ssh.getDisconnectCode() == SshConstants.SSH2_DISCONNECT_NO_MORE_AUTH_METHODS_AVAILABLE
                  || ssh.getDisconnectCode() == SshConstants.SSH2_DISCONNECT_PROTOCOL_ERROR);
   }

   private static String reason(Exception e) {
      Throwable cause = e;
      while (cause.getCause() != null && cause.getCause() != cause) {
         cause = cause.getCause();
      }
      return switch (cause) {
         case UnresolvedAddressException _ -> "There is no computer with this name";
         case UnknownHostException _ -> "There is no computer with this name";
         case TimeoutException _ -> "It does not answer";
         default -> cause.getMessage() == null ? cause.toString() : cause.getMessage().strip();
      };
   }

   /// Signing in again needs `open`, as the credentials are forgotten.
   synchronized void close() {
      credentials = null;
      stop();
   }

   /// From now on, these are used when the connection was lost.
   synchronized void replaceCredentials(Credentials with) {
      credentials = with;
   }

   boolean hasSameHostKey(SshConnection other) {
      return hostKey != null && other.hostKey != null && KeyUtils.compareKeys(hostKey, other.hostKey);
   }

   /// Exceptions are those that NIO prescribes for `path`.
   <T> T request(Path path, Request<T> request) throws IOException {
      SftpClient sftp = take();
      try {
         T result = request.run(sftp);
         giveBack(sftp);
         return result;
      } catch (IOException | RuntimeException e) {
         throw failed(sftp, path, e, "The server refused, without a reason");
      }
   }

   InputStream read(Path path) throws IOException {
      SftpClient sftp = take();
      try {
         return new Reading(sftp, path, sftp.read(path.toString()));
      } catch (IOException | RuntimeException e) {
         throw failed(sftp, path, e, "The server could not read it");
      }
   }

   OutputStream write(Path path, Set<OpenMode> modes) throws IOException {
      SftpClient sftp = take();
      try {
         return new Writing(sftp, path, sftp.write(path.toString(), modes));
      } catch (IOException | RuntimeException e) {
         throw failed(sftp, path, e, "The server could not create it");
      }
   }

   Result execute(String command) throws IOException {
      ByteArrayOutputStream errors = new ByteArrayOutputStream();
      try (ChannelExec channel = session().createExecChannel(command)) {
         channel.setIn(InputStream.nullInputStream());
         channel.setOut(OutputStream.nullOutputStream());
         channel.setErr(errors);
         channel.open().verify(ANSWER_TIMEOUT);
         Set<ClientChannelEvent> events = channel.waitFor(EnumSet.of(ClientChannelEvent.CLOSED), ANSWER_TIMEOUT);
         if (events.contains(ClientChannelEvent.TIMEOUT)) throw new IOException("The server does not answer");
         int exit = channel.getExitStatus() == null ? -1 : channel.getExitStatus();
         return new Result(exit, errors.toString(StandardCharsets.UTF_8));
      }
   }

   private SftpClient take() throws IOException {
      try {
         if (!channels.tryAcquire(ANSWER_TIMEOUT.toSeconds(), TimeUnit.SECONDS)) {
            throw new IOException("The server is busy");
         }
      } catch (InterruptedException e) {
         Thread.currentThread().interrupt();
         throw new InterruptedIOException();
      }
      boolean done = false;
      try {
         ClientSession current = session();
         SftpClient sftp = idle.poll();
         while (sftp != null && (sftp.getClientSession() != current || !sftp.isOpen())) {
            sftp = idle.poll();
         }
         SftpClient taken = sftp == null ? SftpClientFactory.instance().createSftpClient(current) : sftp;
         done = true;
         return taken;
      } finally {
         if (!done) channels.release();
      }
   }

   private void giveBack(SftpClient sftp) {
      idle.push(sftp);
      channels.release();
   }

   /// A client whose request broke off may still get its answer later, so it is not used again.
   private IOException failed(SftpClient sftp, Path path, Exception exception, String unexplained) {
      Exception e = exception instanceof UncheckedIOException unchecked ? unchecked.getCause() : exception;
      if (e instanceof SftpException && sftp.isOpen()) {
         giveBack(sftp);
      } else {
         channels.release();
         closeQuietly(sftp);
      }
      return translate(path, e, unexplained);
   }

   private static void closeQuietly(SftpClient sftp) {
      try {
         sftp.close();
      } catch (IOException e) {
         return;
      }
   }

   private IOException translate(Path path, Exception e, String unexplained) {
      if (!isOpen()) return lost(e);
      String file = path.toString();
      if (e instanceof SftpException refused) {
         return switch (refused.getStatus()) {
            case SftpConstants.SSH_FX_NO_SUCH_FILE, SftpConstants.SSH_FX_NO_SUCH_PATH -> new NoSuchFileException(file);
            case SftpConstants.SSH_FX_PERMISSION_DENIED -> new AccessDeniedException(file);
            case SftpConstants.SSH_FX_FILE_ALREADY_EXISTS -> new FileAlreadyExistsException(file);
            case SftpConstants.SSH_FX_FAILURE -> new RefusedException(file, unexplained);
            default -> new RefusedException(file, refused.getMessage());
         };
      }
      return e instanceof IOException io ? io : new IOException(e.toString(), e);
   }

   private IOException lost(Exception cause) {
      return new IOException("The connection to " + server.host() + " was lost", cause);
   }

   private ClientSession session() throws IOException {
      return isOpen() ? session : reopen();
   }

   private synchronized ClientSession reopen() throws IOException {
      if (isOpen()) return session;
      if (credentials == null) throw new IOException("Not connected to " + server.host());
      if (failed && System.nanoTime() - failedAt < RETRY_AFTER.toNanos()) throw lost(null);
      try {
         open(credentials);
         return session;
      } catch (ServerKeyException e) {
         throw e;
      } catch (IOException e) {
         failed = true;
         failedAt = System.nanoTime();
         throw lost(e);
      }
   }

   private void stop() {
      session = null;
      idle.clear();
      if (client != null) {
         client.stop();
         client = null;
      }
   }

   @FunctionalInterface
   interface Request<T> {

      T run(SftpClient sftp) throws IOException;
   }

   record Result(int exit, String errors) {
   }

   private final class KeyCheck {

      private volatile IOException problem;

      boolean accepts(PublicKey key) {
         try {
            hostKeys.check(server, key);
            hostKey = key;
            return true;
         } catch (IOException e) {
            problem = e;
            return false;
         }
      }
   }

   private final class Reading extends InputStream {

      private final SftpClient sftp;
      private final Path path;
      private final InputStream in;
      private boolean ended;
      private boolean closed;

      Reading(SftpClient sftp, Path path, InputStream in) {
         this.sftp = sftp;
         this.path = path;
         this.in = in;
      }

      @Override
      public int read() throws IOException {
         byte[] one = new byte[1];
         return read(one, 0, 1) < 0 ? -1 : one[0] & 0xFF;
      }

      @Override
      public int read(byte[] buffer, int offset, int length) throws IOException {
         try {
            int read = in.read(buffer, offset, length);
            ended = read < 0;
            return read;
         } catch (IOException | RuntimeException e) {
            ended = false;
            throw translate(path, e, "The server could not read it");
         }
      }

      /// What was asked for in advance may still be on its way, so the client is only kept after a complete file.
      @Override
      public void close() {
         if (closed) return;
         closed = true;
         try {
            in.close();
         } catch (IOException | RuntimeException e) {
            ended = false;
         }
         if (ended) {
            giveBack(sftp);
         } else {
            channels.release();
            closeQuietly(sftp);
         }
      }
   }

   private final class Writing extends OutputStream {

      private static final String NOT_STORED = "The server could not store it. Its disk may be full";

      private final SftpClient sftp;
      private final Path path;
      private final OutputStream out;
      private boolean broken;
      private boolean closed;

      Writing(SftpClient sftp, Path path, OutputStream out) {
         this.sftp = sftp;
         this.path = path;
         this.out = out;
      }

      @Override
      public void write(int b) throws IOException {
         write(new byte[] {(byte) b}, 0, 1);
      }

      @Override
      public void write(byte[] buffer, int offset, int length) throws IOException {
         try {
            out.write(buffer, offset, length);
         } catch (IOException | RuntimeException e) {
            broken = true;
            throw translate(path, e, NOT_STORED);
         }
      }

      /// The answers to the last writes arrive here, so this can fail too.
      @Override
      public void close() throws IOException {
         if (closed) return;
         closed = true;
         try {
            out.close();
         } catch (IOException | RuntimeException e) {
            broken = true;
            throw translate(path, e, NOT_STORED);
         } finally {
            if (broken) {
               channels.release();
               closeQuietly(sftp);
            } else {
               giveBack(sftp);
            }
         }
      }
   }
}
