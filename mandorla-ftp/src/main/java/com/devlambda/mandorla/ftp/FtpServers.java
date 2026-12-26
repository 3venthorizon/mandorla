package com.devlambda.mandorla.ftp;

import com.devlambda.mandorla.core.server.Protocol;
import com.devlambda.mandorla.core.server.Server;
import com.devlambda.mandorla.core.server.Servers;
import com.devlambda.mandorla.core.server.SignIn;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ConcurrentHashMap;

/// Servers over FTP, encrypted wherever the server can do that.
public final class FtpServers implements Servers, AutoCloseable {

   private static final String TICKETS = "jdk.tls.client.enableSessionTicketExtension";
   private static final String ANONYMOUS_PASSWORD = "guest@";

   private final Certificates certificates;
   private final Map<Server, FtpFileSystem> systems = new ConcurrentHashMap<>();

   /// `certificates` is the file for the certificates that the user accepts.
   ///
   /// Has to be made before anything uses TLS: vsftpd gives its session tickets a life so long that the JDK throws them
   /// away, and then refuses the transfer that did not resume the session. Without tickets both remember the session
   /// itself. This is only about TLS 1.2; what else the app connects to uses 1.3.
   public FtpServers(Path certificates) {
      this.certificates = new Certificates(certificates.toAbsolutePath());
      if (System.getProperty(TICKETS) == null) System.setProperty(TICKETS, "false");
   }

   @Override
   public Connected connect(Server server, SignIn questions) throws IOException {
      FtpFileSystem files = systems.computeIfAbsent(server,
            s -> new FtpFileSystem(s, new FtpConnection(s, certificates)));
      boolean usable = files.connection().isUsable();
      if (!usable) signIn(files, questions);
      return new Connected(server, new FtpFileSource(files, () -> name(server)), files.home(),
            !usable && !server.anonymous());
   }

   @Override
   public void disconnect(Server server) {
      FtpFileSystem files = systems.get(server);
      if (files != null) files.close();
   }

   @Override
   public void close() {
      systems.values().forEach(FtpFileSystem::close);
   }

   private void signIn(FtpFileSystem files, SignIn questions) throws IOException {
      Server server = files.server();
      FtpClient client = reach(files, questions);
      boolean done = false;
      try {
         boolean again = false;
         while (!done) {
            String password = password(server, questions, again);
            // Servers hang up while the user is typing, or after a wrong password.
            if (!isAlive(client)) {
               FtpConnection.drop(client);
               client = reach(files, questions);
            }
            done = opens(files, client, password);
            again = true;
         }
      } finally {
         if (!done) FtpConnection.drop(client);
      }
   }

   private static String password(Server server, SignIn questions, boolean again) {
      if (server.anonymous()) return ANONYMOUS_PASSWORD;
      return questions.password(server, again).orElseThrow(CancellationException::new);
   }

   private static boolean isAlive(FtpClient client) {
      try {
         client.noop();
         return true;
      } catch (IOException e) {
         return false;
      }
   }

   /// False if the server refuses the password.
   private static boolean opens(FtpFileSystem files, FtpClient client, String password) throws IOException {
      try {
         client.signIn(password);
      } catch (SignInRefusedException e) {
         if (files.server().anonymous()) throw e;
         return false;
      }
      files.connection().start(client, password);
      return true;
   }

   /// Connects and asks what has to be known before a password may be sent.
   private FtpClient reach(FtpFileSystem files, SignIn questions) throws IOException {
      try {
         FtpClient client = files.connection().reach();
         boolean allowed = false;
         try {
            allowed = client.encrypted() || allowsOpenly(files, questions);
         } finally {
            if (!allowed) FtpConnection.drop(client);
         }
         if (!allowed) throw new CancellationException();
         return client;
      } catch (CertificateProblem e) {
         String fingerprint = e.unknownFingerprint().orElseThrow(() -> e);
         if (!questions.trusts(files.server(), fingerprint)) throw new CancellationException();
         certificates.add(files.server(), fingerprint);
         return reach(files, questions);
      }
   }

   private boolean allowsOpenly(FtpFileSystem files, SignIn questions) throws IOException {
      if (files.connection().openly()) return true;
      if (certificates.knows(files.server())) {
         throw new IOException("It offered encryption before and no longer does, so someone may want to read along.\n"
               + "If that is as it should be, remove its line from " + certificates);
      }
      if (!questions.unencrypted(files.server())) return false;
      files.connection().allowOpenly();
      return true;
   }

   /// Not only the host, as the same computer may be open over SFTP too.
   private String name(Server server) {
      long same = systems.values().stream()
            .filter(f -> f.server().host().equals(server.host()) && f.connection().isOpen())
            .count();
      String prefix = server.protocol() == Protocol.FTPS ? "ftps://" : "ftp://";
      return same > 1 ? server.toString() : prefix + server.host();
   }
}
