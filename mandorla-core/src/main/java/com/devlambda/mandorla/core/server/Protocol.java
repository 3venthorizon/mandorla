package com.devlambda.mandorla.core.server;

import java.util.Locale;

/// How a server is spoken to.
public enum Protocol {
   SFTP(22),
   /// Encrypted if the server offers it.
   FTP(21),
   /// Encrypted from the start.
   FTPS(990);

   private final int usualPort;

   Protocol(int usualPort) {
      this.usualPort = usualPort;
   }

   public int usualPort() {
      return usualPort;
   }

   String prefix() {
      return name().toLowerCase(Locale.ROOT) + "://";
   }
}
