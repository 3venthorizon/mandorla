package com.devlambda.mandorla.ftp;

import com.devlambda.mandorla.core.server.Protocol;
import com.devlambda.mandorla.core.server.Server;
import org.apache.ftpserver.ConnectionConfigFactory;
import org.apache.ftpserver.DataConnectionConfigurationFactory;
import org.apache.ftpserver.FtpServer;
import org.apache.ftpserver.FtpServerFactory;
import org.apache.ftpserver.ftplet.FtpException;
import org.apache.ftpserver.listener.ListenerFactory;
import org.apache.ftpserver.ssl.SslConfigurationFactory;
import org.apache.ftpserver.usermanager.impl.BaseUser;
import org.apache.ftpserver.usermanager.impl.ConcurrentLoginPermission;
import org.apache.ftpserver.usermanager.impl.WritePermission;

import java.io.IOException;
import java.net.ServerSocket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/// The server of the library, which shows `folder` as its root to `amy`, `root` and everybody. The password is
/// `secret`.
final class TestServer implements AutoCloseable {

   private static final String PASSWORD = "changeit";

   private final Path folder;
   private final int port;
   private final Protocol protocol;
   private Path certificate;
   private FtpServer running;

   /// Without encryption if there is no `certificate`.
   TestServer(Path folder, Protocol protocol, Path certificate) throws IOException {
      this.folder = Files.createDirectories(folder);
      this.protocol = protocol;
      this.certificate = certificate;
      try (ServerSocket free = new ServerSocket(0)) {
         port = free.getLocalPort();
      }
      start();
   }

   /// Makes a certificate that nobody knows.
   static Path certificate(Path file) throws IOException {
      Process process = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "keytool").toString(),
            "-genkeypair", "-keystore", file.toString(), "-storepass", PASSWORD, "-keyalg", "EC", "-alias", "ftp",
            "-dname", "CN=test").redirectErrorStream(true).start();
      try {
         String output = new String(process.getInputStream().readAllBytes());
         if (process.waitFor() != 0) throw new IOException(output);
         return file;
      } catch (InterruptedException e) {
         throw new IOException(e);
      }
   }

   void start() throws IOException {
      ListenerFactory listener = new ListenerFactory();
      listener.setServerAddress("127.0.0.1");
      listener.setPort(port);
      if (certificate != null) {
         SslConfigurationFactory ssl = new SslConfigurationFactory();
         ssl.setKeystoreFile(certificate.toFile());
         ssl.setKeystorePassword(PASSWORD);
         ssl.setSslProtocol(new String[] {"TLSv1.2"});
         listener.setSslConfiguration(ssl.createSslConfiguration());
         listener.setImplicitSsl(protocol == Protocol.FTPS);
         DataConnectionConfigurationFactory data = new DataConnectionConfigurationFactory();
         data.setImplicitSsl(protocol == Protocol.FTPS);
         listener.setDataConnectionConfiguration(data.createDataConnectionConfiguration());
      }
      FtpServerFactory factory = new FtpServerFactory();
      factory.addListener("default", listener.createListener());
      ConnectionConfigFactory connections = new ConnectionConfigFactory();
      connections.setAnonymousLoginEnabled(true);
      connections.setLoginFailureDelay(0);
      factory.setConnectionConfig(connections.createConnectionConfig());
      try {
         for (String name : List.of("amy", "root", "anonymous")) {
            factory.getUserManager().save(user(name));
         }
         running = factory.createServer();
         running.start();
      } catch (FtpException e) {
         throw new IOException(e);
      }
   }

   private BaseUser user(String name) {
      BaseUser user = new BaseUser();
      user.setName(name);
      user.setPassword("secret");
      user.setHomeDirectory(folder.toString());
      user.setAuthorities(List.of(new WritePermission(), new ConcurrentLoginPermission(0, 0)));
      return user;
   }

   void stop() {
      running.stop();
   }

   void useCertificate(Path other) {
      certificate = other;
   }

   Server as(String user) {
      return new Server(protocol, user, "127.0.0.1", port);
   }

   Path folder() {
      return folder;
   }

   @Override
   public void close() {
      stop();
   }
}
