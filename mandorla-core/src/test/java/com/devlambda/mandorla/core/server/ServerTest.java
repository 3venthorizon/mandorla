package com.devlambda.mandorla.core.server;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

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
   void refusesWhatIsNoServer() {
      for (String text : List.of("", "web01", "@web01", "amy@", "amy@-oProxy", "amy@web01:0", "amy@web01:70000",
            "amy@web01:x", "a b@web01", "amy@web01/x", "amy@web 01")) {
         assertEquals(Optional.empty(), Server.parse(text), text);
      }
   }
}
