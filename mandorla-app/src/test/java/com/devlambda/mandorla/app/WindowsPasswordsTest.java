package com.devlambda.mandorla.app;

import com.devlambda.mandorla.core.server.Protocol;
import com.devlambda.mandorla.core.server.Server;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;

import java.io.IOException;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

@EnabledOnOs(OS.WINDOWS)
class WindowsPasswordsTest {

   private static final Server NAS = new Server(Protocol.FTP, "amy", "nas.invalid", 21);

   /// In the real Credential Manager, under a name of its own.
   private final WindowsPasswords passwords = new WindowsPasswords("Mandorla test " + UUID.randomUUID() + ": ");

   @Test
   void keepsReplacesAndForgets() throws IOException {
      assertEquals(Optional.empty(), passwords.find(NAS));
      passwords.forget(NAS);
      try {
         passwords.save(NAS, "old");
         passwords.save(NAS, "pässwörd 日本 \"'");
         assertEquals(Optional.of("pässwörd 日本 \"'"), passwords.find(NAS));
         assertEquals(Optional.empty(), passwords.find(new Server(Protocol.FTPS, "amy", "nas.invalid", 990)));
      } finally {
         passwords.forget(NAS);
      }
      assertEquals(Optional.empty(), passwords.find(NAS));
   }
}
