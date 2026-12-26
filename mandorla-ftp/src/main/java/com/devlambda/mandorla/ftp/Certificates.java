package com.devlambda.mandorla.ftp;

import com.devlambda.mandorla.core.server.Server;

import java.io.IOException;
import java.net.Socket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.cert.CertificateEncodingException;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;
import java.util.HexFormat;
import java.util.List;
import java.util.stream.Stream;
import javax.net.ssl.SSLEngine;
import javax.net.ssl.TrustManager;
import javax.net.ssl.TrustManagerFactory;
import javax.net.ssl.X509ExtendedTrustManager;

/// The certificates that the user accepted, one line each: the host and port, and the fingerprint. For servers with a
/// certificate that everybody trusts, a word stands in its place, so that we notice if one stops offering encryption.
final class Certificates {

   private static final String PUBLIC = "public";

   private final Path file;
   private final X509ExtendedTrustManager everybody;

   Certificates(Path file) {
      this.file = file;
      this.everybody = trustedByEverybody();
   }

   /// Whether it was encrypted before.
   boolean knows(Server server) throws IOException {
      return !known(server).isEmpty();
   }

   synchronized void add(Server server, String fingerprint) throws IOException {
      append(server, fingerprint);
   }

   @Override
   public String toString() {
      return file.toString();
   }

   /// For one connection.
   Check check(Server server) {
      return new Check(server);
   }

   private synchronized void append(Server server, String entry) throws IOException {
      if (known(server).contains(entry)) return;
      Files.createDirectories(file.getParent());
      Files.writeString(file, address(server) + " " + entry + "\n", StandardOpenOption.CREATE,
            StandardOpenOption.APPEND);
   }

   private List<String> known(Server server) throws IOException {
      if (!Files.exists(file)) return List.of();
      String start = address(server) + " ";
      try (Stream<String> lines = Files.lines(file)) {
         return lines
               .filter(l -> l.startsWith(start))
               .map(l -> l.substring(start.length()).strip())
               .toList();
      }
   }

   private static String address(Server server) {
      return server.host() + ":" + server.port();
   }

   private static String fingerprint(X509Certificate certificate) throws CertificateEncodingException {
      try {
         byte[] digest = MessageDigest.getInstance("SHA-256").digest(certificate.getEncoded());
         return HexFormat.ofDelimiter(":").withUpperCase().formatHex(digest);
      } catch (NoSuchAlgorithmException e) {
         throw new IllegalStateException(e);
      }
   }

   private static X509ExtendedTrustManager trustedByEverybody() {
      try {
         TrustManagerFactory factory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
         factory.init((KeyStore) null);
         for (TrustManager manager : factory.getTrustManagers()) {
            if (manager instanceof X509ExtendedTrustManager found) return found;
         }
         throw new IllegalStateException("No trust manager");
      } catch (GeneralSecurityException e) {
         throw new IllegalStateException(e);
      }
   }

   /// Remembers why it refused, as the exceptions of TLS bury that.
   final class Check extends X509ExtendedTrustManager {

      private final Server server;
      private volatile CertificateProblem problem;

      private Check(Server server) {
         this.server = server;
      }

      CertificateProblem problem() {
         return problem;
      }

      /// The name of the host is compared too, as `FtpClient` asks for that.
      @Override
      public void checkServerTrusted(X509Certificate[] chain, String type, Socket socket)
            throws CertificateException {
         try {
            try {
               everybody.checkServerTrusted(chain, type, socket);
               append(server, PUBLIC);
            } catch (CertificateException e) {
               checkAccepted(fingerprint(chain[0]));
            }
         } catch (CertificateProblem e) {
            problem = e;
            throw new CertificateException(e);
         } catch (IOException e) {
            throw new CertificateException(e);
         }
      }

      @Override
      public void checkServerTrusted(X509Certificate[] chain, String type) throws CertificateException {
         throw new CertificateException("Only for sockets");
      }

      @Override
      public void checkServerTrusted(X509Certificate[] chain, String type, SSLEngine engine)
            throws CertificateException {
         throw new CertificateException("Only for sockets");
      }

      @Override
      public void checkClientTrusted(X509Certificate[] chain, String type) throws CertificateException {
         throw new CertificateException("Not a server");
      }

      @Override
      public void checkClientTrusted(X509Certificate[] chain, String type, Socket socket) throws CertificateException {
         throw new CertificateException("Not a server");
      }

      @Override
      public void checkClientTrusted(X509Certificate[] chain, String type, SSLEngine engine)
            throws CertificateException {
         throw new CertificateException("Not a server");
      }

      @Override
      public X509Certificate[] getAcceptedIssuers() {
         return new X509Certificate[0];
      }

      private void checkAccepted(String shown) throws IOException {
         List<String> accepted = known(server).stream()
               .filter(k -> !PUBLIC.equals(k))
               .toList();
         if (accepted.contains(shown)) return;
         if (accepted.isEmpty()) throw CertificateProblem.unknown(shown);
         throw CertificateProblem.refused("It shows another certificate than before, so it may be another computer "
               + "posing as " + server.host() + ".\nIf it was set up anew, remove its line from " + file);
      }
   }
}
