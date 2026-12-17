package com.devlambda.mandorla.sftp;

import com.devlambda.mandorla.core.server.Server;
import org.apache.sshd.common.file.virtualfs.VirtualFileSystemFactory;
import org.apache.sshd.common.util.security.SecurityUtils;
import org.apache.sshd.server.SshServer;
import org.apache.sshd.server.config.keys.AuthorizedKeysAuthenticator;
import org.apache.sshd.sftp.server.SftpSubsystemFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.PublicKey;
import java.util.ArrayList;
import java.util.List;

/// The server of the library, which shows `folder` as its root. The password is `secret`.
final class TestServer implements AutoCloseable {

   private final Path folder;
   private final List<KeyPair> hostKeys = new ArrayList<>();
   private SshServer running;
   private int port;

   TestServer(Path folder) throws IOException {
      this.folder = Files.createDirectories(folder);
      hostKeys.add(key("EC", 256));
      start();
   }

   static KeyPair key(String algorithm, int size) {
      try {
         var generator = SecurityUtils.getKeyPairGenerator(algorithm);
         generator.initialize(size);
         return generator.generateKeyPair();
      } catch (GeneralSecurityException e) {
         throw new IllegalStateException(e);
      }
   }

   void start() throws IOException {
      running = SshServer.setUpDefaultServer();
      running.setHost("127.0.0.1");
      running.setPort(port);
      running.setKeyPairProvider(s -> hostKeys);
      running.setPasswordAuthenticator((user, password, s) -> "secret".equals(password));
      running.setPublickeyAuthenticator((user, key, s) -> accepts(key));
      running.setFileSystemFactory(new VirtualFileSystemFactory(folder));
      running.setSubsystemFactories(List.of(new SftpSubsystemFactory()));
      running.start();
      port = running.getPort();
   }

   private boolean accepts(PublicKey key) {
      Path file = folder.resolve(".ssh").resolve("authorized_keys");
      return Files.exists(file) && new AuthorizedKeysAuthenticator(file).authenticate("amy", key, null);
   }

   void stop() throws IOException {
      running.stop(true);
   }

   void useHostKeys(KeyPair... keys) {
      hostKeys.clear();
      hostKeys.addAll(List.of(keys));
   }

   Server as(String user) {
      return new Server(user, "127.0.0.1", port);
   }

   Path folder() {
      return folder;
   }

   @Override
   public void close() throws IOException {
      stop();
   }
}
