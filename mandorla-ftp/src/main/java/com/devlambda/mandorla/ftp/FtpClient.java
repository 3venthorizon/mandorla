package com.devlambda.mandorla.ftp;

import com.devlambda.mandorla.core.server.Protocol;
import com.devlambda.mandorla.core.server.Server;
import com.devlambda.mandorla.ftp.Certificates.Check;
import jdk.net.ExtendedSocketOptions;
import org.apache.commons.net.ftp.FTP;
import org.apache.commons.net.ftp.FTPReply;
import org.apache.commons.net.ftp.FTPSClient;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.InetAddress;
import java.net.Socket;
import java.net.SocketException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystemException;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.time.Duration;
import java.util.Locale;
import javax.net.SocketFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLException;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.TrustManager;

/// One control connection, which transfers one file or listing at a time. Encrypted if the server can do that.
///
/// Strict servers want each data connection to resume the TLS session of the control connection, which the library does
/// not do. The JDK finds the session to resume by the host and port of the socket, so ours claim the port of the
/// control connection. For the same reason each client has its own `SSLContext`, which keeps the sessions.
final class FtpClient extends FTPSClient {

   private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(15);
   private static final Duration ANSWER_TIMEOUT = Duration.ofSeconds(30);
   private static final int COMMAND_OK = 200;
   private static final int SYSTEM = 215;
   private static final int SECONDS_UNTIL_KEEP_ALIVE = 30;
   /// With TLS 1.3 a session can be resumed only as often as the server handed out tickets for it.
   private static final String[] VERSIONS = {"TLSv1.2"};

   private final Server server;
   private final Check check;
   private final SSLContext context;
   private boolean encrypted = true;
   private String home;
   private boolean windows;

   FtpClient(Server server, Check check) {
      this(server, check, context(check));
   }

   private FtpClient(Server server, Check check, SSLContext context) {
      super(server.protocol() == Protocol.FTPS, context);
      this.server = server;
      this.check = check;
      this.context = context;
      setEndpointCheckingEnabled(true);
      setEnabledProtocols(VERSIONS);
      setControlEncoding(StandardCharsets.UTF_8);
      setConnectTimeout((int) CONNECT_TIMEOUT.toMillis());
      setDefaultTimeout((int) ANSWER_TIMEOUT.toMillis());
      setDataTimeout(ANSWER_TIMEOUT);
   }

   private static SSLContext context(Check check) {
      try {
         SSLContext context = SSLContext.getInstance("TLS");
         context.init(null, new TrustManager[] {check}, null);
         return context;
      } catch (GeneralSecurityException e) {
         throw new IllegalStateException(e);
      }
   }

   /// Nothing about the user is sent yet. `encrypted` tells what came of it.
   void connect() throws IOException {
      try {
         connect(server.host(), server.port());
      } catch (IOException e) {
         throw check.problem() == null ? e : check.problem();
      }
   }

   boolean encrypted() {
      return encrypted;
   }

   void signIn(String password) throws IOException {
      if (!login(server.user(), password)) throw new SignInRefusedException(reason());
      if (encrypted) {
         execPBSZ(0);
         if (sendCommand("PROT", "P") != COMMAND_OK) {
            throw new IOException("It encrypts the sign-in, but not the files");
         }
         setSocketFactory(new DataSockets(getRemotePort()));
      }
      enterLocalPassiveMode();
      setUseEPSVwithIPv4(true);
      if (!setFileType(FTP.BINARY_FILE_TYPE)) throw new IOException(reason());
      if (hasFeature("UTF8")) sendCommand("OPTS", "UTF8 ON");
      else useEncoding(StandardCharsets.ISO_8859_1);
      home = printWorkingDirectory();
      windows = syst() == SYSTEM && reason().toUpperCase(Locale.ROOT).startsWith("WINDOWS");
   }

   /// The folder it was in after signing in.
   String home() {
      return home;
   }

   /// Whether it knows no links, and takes `a` and `A` for the same name.
   boolean windows() {
      return windows;
   }

   /// The last answer of the server, without its number.
   String reason() {
      String[] lines = getReplyStrings();
      String last = lines == null || lines.length == 0 ? "" : lines[lines.length - 1];
      String text = last.length() > 4 ? last.substring(4).strip() : "";
      return text.isEmpty() ? "The server refused, without a reason" : text;
   }

   /// Runs `action` in the folder, or gives null if it is none. Goes out again afterwards, as some servers do not let a
   /// folder be deleted while a connection is in it.
   <T> T visit(Path folder, Visit<T> action) throws IOException {
      if (!changeWorkingDirectory(folder.toString())) return null;
      T result;
      try {
         result = action.run();
      } catch (FileSystemException e) {
         changeWorkingDirectory("/");
         throw e;
      }
      changeWorkingDirectory("/");
      return result;
   }

   @FunctionalInterface
   interface Visit<T> {

      T run() throws IOException;
   }

   /// Null if the server refuses the command.
   Socket open(String command, String argument) throws IOException {
      return _openDataConnection_(command, argument);
   }

   /// The library does not look at line breaks in names, with which a file could make us send other commands.
   @Override
   public int sendCommand(String command, String argument) throws IOException {
      if (argument != null && (argument.indexOf('\r') >= 0 || argument.indexOf('\n') >= 0)) {
         throw new LineBreakException();
      }
      return super.sendCommand(command, argument);
   }

   @Override
   protected void _connectAction_() throws IOException {
      // So that the control connection survives a long transfer, during which it is silent.
      _socket_.setKeepAlive(true);
      if (_socket_.supportedOptions().contains(ExtendedSocketOptions.TCP_KEEPIDLE)) {
         _socket_.setOption(ExtendedSocketOptions.TCP_KEEPIDLE, SECONDS_UNTIL_KEEP_ALIVE);
      }
      super._connectAction_();
   }

   /// The library would give up if the server does not know the command.
   @Override
   protected void execAUTH() throws IOException {
      if (!FTPReply.isPositiveCompletion(getReplyCode())) throw new IOException(reason());
      try {
         super.execAUTH();
      } catch (SSLException e) {
         encrypted = false;
      }
   }

   @Override
   protected void sslNegotiation() throws IOException {
      if (encrypted) super.sslNegotiation();
   }

   @Override
   protected Socket _openDataConnection_(String command, String argument) throws IOException {
      Socket plain = super._openDataConnection_(command, argument);
      if (plain == null || !encrypted) return plain;
      SSLSocket socket = null;
      try {
         socket = (SSLSocket) context.getSocketFactory().createSocket(plain, _hostname_, getRemotePort(), true);
         socket.setUseClientMode(true);
         socket.setEnabledProtocols(VERSIONS);
         // As on the control connection, or its session is not taken.
         SSLParameters parameters = socket.getSSLParameters();
         parameters.setEndpointIdentificationAlgorithm("HTTPS");
         socket.setSSLParameters(parameters);
         socket.startHandshake();
         return socket;
      } catch (IOException e) {
         plain.close();
         throw e;
      }
   }

   private void useEncoding(Charset encoding) throws IOException {
      setControlEncoding(encoding);
      _controlInput_ = new BufferedReader(new InputStreamReader(_socket_.getInputStream(), encoding));
      _controlOutput_ = new BufferedWriter(new OutputStreamWriter(_socket_.getOutputStream(), encoding));
   }

   static final class LineBreakException extends IOException {

      private static final long serialVersionUID = 1L;

      LineBreakException() {
         super("FTP cannot have line breaks in names");
      }
   }

   /// The library only calls the method without parameters, and connects the socket itself.
   private static final class DataSockets extends SocketFactory {

      private final int controlPort;

      DataSockets(int controlPort) {
         this.controlPort = controlPort;
      }

      @Override
      public Socket createSocket() {
         return new Socket() {

            @Override
            public int getPort() {
               return controlPort;
            }
         };
      }

      @Override
      public Socket createSocket(String host, int port) throws SocketException {
         throw new SocketException();
      }

      @Override
      public Socket createSocket(InetAddress host, int port) throws SocketException {
         throw new SocketException();
      }

      @Override
      public Socket createSocket(String host, int port, InetAddress local, int localPort) throws SocketException {
         throw new SocketException();
      }

      @Override
      public Socket createSocket(InetAddress host, int port, InetAddress local, int localPort) throws SocketException {
         throw new SocketException();
      }
   }
}
