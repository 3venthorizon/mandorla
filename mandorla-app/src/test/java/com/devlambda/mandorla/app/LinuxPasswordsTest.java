package com.devlambda.mandorla.app;

import com.devlambda.mandorla.core.server.Protocol;
import com.devlambda.mandorla.core.server.Server;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.io.IOException;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/// Needs `secret-tool` and an unlocked keyring. Without a desktop, after installing `libsecret-tools`, `gnome-keyring`
/// and `dbus`:
///
///     dbus-run-session -- sh -c 'echo secret | gnome-keyring-daemon --unlock --components=secrets
///        MANDORLA_KEYRING=yes ./mvnw -pl mandorla-app -am verify'
@EnabledIfEnvironmentVariable(named = "MANDORLA_KEYRING", matches = ".+")
class LinuxPasswordsTest {

   private static final Server NAS = new Server(Protocol.FTP, "amy", "nas.invalid", 21);

   private final LinuxPasswords passwords = new LinuxPasswords();

   @Test
   void keepsReplacesAndForgets() throws IOException {
      assertTrue(passwords.available());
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
