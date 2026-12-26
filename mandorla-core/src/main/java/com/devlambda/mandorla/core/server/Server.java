package com.devlambda.mandorla.core.server;

import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/// An account on another computer. As text it is `user@host`, with `:port` unless that is the usual one, and with
/// `ftp://` or `ftps://` before it for these.
public record Server(Protocol protocol, String user, String host, int port) {

   /// The account for everybody on an FTP server. It needs no password and is not shown.
   public static final String ANONYMOUS = "anonymous";

   /// The user may contain an `@`, as in some companies. An IPv6 address is in brackets.
   private static final Pattern TEXT = Pattern.compile("(?:(?<protocol>sftp|ftps?)://)?(?:(?<user>[^\\s:]+)@)?"
         + "(?:\\[(?<ip>[0-9a-fA-F:.]+)]|(?<host>[\\p{Alnum}_][\\p{Alnum}._-]*))(?::(?<port>\\d{1,5}))?/?",
         Pattern.CASE_INSENSITIVE);

   /// Over SFTP.
   public Server(String user, String host, int port) {
      this(Protocol.SFTP, user, host, port);
   }

   public static Optional<Server> parse(String text) {
      Matcher matcher = TEXT.matcher(text.strip());
      if (!matcher.matches()) return Optional.empty();
      String prefix = matcher.group("protocol");
      Protocol protocol = prefix == null ? Protocol.SFTP : Protocol.valueOf(prefix.toUpperCase(Locale.ROOT));
      String user = matcher.group("user");
      if (user == null && protocol == Protocol.SFTP) return Optional.empty();
      int port = matcher.group("port") == null ? protocol.usualPort() : Integer.parseInt(matcher.group("port"));
      String host = matcher.group("ip") == null ? matcher.group("host") : matcher.group("ip");
      if (port < 1 || port > 65535) return Optional.empty();
      return Optional.of(new Server(protocol, user == null ? ANONYMOUS : user, host.toLowerCase(Locale.ROOT), port));
   }

   public boolean anonymous() {
      return protocol != Protocol.SFTP && ANONYMOUS.equals(user);
   }

   @Override
   public String toString() {
      String prefix = protocol == Protocol.SFTP ? "" : protocol.prefix();
      String name = host.contains(":") ? "[" + host + "]" : host;
      return prefix + (anonymous() ? "" : user + "@") + name + (port == protocol.usualPort() ? "" : ":" + port);
   }
}
