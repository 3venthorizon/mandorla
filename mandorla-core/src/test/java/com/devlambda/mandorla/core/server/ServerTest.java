package com.devlambda.mandorla.core.server;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ServerTest {

   @Test
   void readsWhatItWrites() {
      for (Server server : List.of(new Server("amy", "web01", 22), new Server("amy", "10.0.0.5", 2222),
            new Server("amy@corp", "web_1.example.org", 22), new Server("amy", "fe80::1", 2222))) {
         assertEquals(Optional.of(server), Server.parse(server.toString()));
      }
      assertEquals(Optional.of(new Server("Amy", "web01", 22)), Server.parse("  Amy@WEB01:22 "));
   }

   @Test
   void readsFtpServers() {
      for (String text : List.of("ftp://amy@web01", "ftps://amy@web01", "ftp://amy@corp@web01:2121", "ftp://web01",
            "ftps://[fe80::1]:21")) {
         assertEquals(text, Server.parse(text).orElseThrow().toString());
      }
      assertEquals(Optional.of(new Server(Protocol.FTP, "amy", "web01", 21)), Server.parse("FTP://amy@WEB01:21/"));
      assertEquals(Optional.of(new Server(Protocol.FTPS, "amy", "web01", 990)), Server.parse("ftps://amy@web01"));
      assertEquals(Optional.of(new Server("amy", "web01", 22)), Server.parse("sftp://amy@web01"));
      assertTrue(Server.parse("ftp://anonymous@web01").orElseThrow().anonymous());
      assertFalse(new Server("anonymous", "web01", 22).anonymous());
   }

   @Test
   void refusesWhatIsNoServer() {
      for (String text : List.of("", "web01", "@web01", "amy@", "amy@-oProxy", "amy@web01:0", "amy@web01:70000",
            "amy@web01:x", "a b@web01", "amy@web01/x", "amy@web 01", "sftp://web01", "http://amy@web01",
            "ftp://amy:secret@web01",
            "ftp://amy@web01/x")) {
         assertEquals(Optional.empty(), Server.parse(text), text);
      }
   }
}
