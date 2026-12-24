package com.devlambda.mandorla.core.server;

import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/// An account on another computer. As text it is `user@host`, with `:port` unless that is the usual one.
public record Server(String user, String host, int port) {

   public static final int USUAL_PORT = 22;

   /// The user may contain an `@`, as in some companies. An IPv6 address is in brackets.
   private static final Pattern TEXT = Pattern.compile("(?<user>[^\\s:]+)"
         + "@(?:\\[(?<ip>[0-9a-fA-F:.]+)]|(?<host>[\\p{Alnum}_][\\p{Alnum}._-]*))(?::(?<port>\\d{1,5}))?");

   public static Optional<Server> parse(String text) {
      Matcher matcher = TEXT.matcher(text.strip());
      if (!matcher.matches()) return Optional.empty();
      int port = matcher.group("port") == null ? USUAL_PORT : Integer.parseInt(matcher.group("port"));
      String host = matcher.group("ip") == null ? matcher.group("host") : matcher.group("ip");
      if (port < 1 || port > 65535) return Optional.empty();
      return Optional.of(new Server(matcher.group("user"), host.toLowerCase(Locale.ROOT), port));
   }

   @Override
   public String toString() {
      String name = host.contains(":") ? "[" + host + "]" : host;
      return user + "@" + name + (port == USUAL_PORT ? "" : ":" + port);
   }
}
