package com.devlambda.mandorla.sftp;

import com.devlambda.mandorla.core.server.Server;
import org.apache.sshd.client.config.hosts.KnownHostEntry;
import org.apache.sshd.common.NamedFactory;
import org.apache.sshd.common.config.keys.KeyUtils;
import org.apache.sshd.common.config.keys.PublicKeyEntry;
import org.apache.sshd.common.signature.Signature;

import java.io.IOException;
import java.nio.file.Path;
import java.security.PublicKey;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/// The servers known to this computer, in the `known_hosts` file that `ssh` uses too.
final class HostKeys {

   private static final String REVOKED = "revoked";

   private final Path file;

   HostKeys(Path file) {
      this.file = file;
   }

   /// Fails unless this is the key that the server had before.
   void check(Server server, PublicKey key) throws IOException {
      List<KnownHostEntry> entries = entries(server);
      String shown = PublicKeyEntry.toString(key);
      boolean revoked = entries.stream()
            .anyMatch(e -> REVOKED.equals(e.getMarker()) && text(e).equals(shown));
      if (revoked) throw ServerKeyException.refused("The key of this server was revoked in " + file);
      List<KnownHostEntry> keys = entries.stream()
            .filter(e -> isEmpty(e.getMarker()))
            .toList();
      if (keys.isEmpty()) throw ServerKeyException.unknown(key);
      boolean known = keys.stream()
            .anyMatch(e -> text(e).equals(shown));
      if (!known) {
         throw ServerKeyException.refused("It shows another key than before, so it may be another computer posing as "
               + server.host() + ".\nIf it was set up anew, remove its line from " + file);
      }
   }

   synchronized void add(Server server, PublicKey key) throws IOException {
      boolean usual = server.port() == server.protocol().usualPort();
      String host = usual ? server.host() : "[" + server.host() + "]:" + server.port();
      TextFile.append(file, host + " " + PublicKeyEntry.toString(key));
   }

   /// A server has keys of several kinds. The kind we know has to be asked for first, or a known server would look
   /// like another one.
   List<NamedFactory<Signature>> inOrderFor(Server server, List<NamedFactory<Signature>> kinds) throws IOException {
      Set<String> known = entries(server).stream()
            .map(e -> e.getKeyEntry().getKeyType())
            .collect(Collectors.toSet());
      List<NamedFactory<Signature>> ordered = new ArrayList<>(kinds);
      ordered.sort(Comparator.comparing(k -> !known.contains(KeyUtils.getCanonicalKeyType(k.getName()))));
      return ordered;
   }

   private List<KnownHostEntry> entries(Server server) throws IOException {
      return TextFile.lines(file).stream()
            .map(HostKeys::parse)
            .filter(Objects::nonNull)
            .filter(e -> e.getKeyEntry() != null && e.isHostMatch(server.host(), server.port()))
            .toList();
   }

   /// Null for a comment, and for what is not understood.
   private static KnownHostEntry parse(String line) {
      try {
         return KnownHostEntry.parseKnownHostEntry(line);
      } catch (RuntimeException e) {
         return null;
      }
   }

   private static String text(KnownHostEntry entry) {
      return entry.getKeyEntry().getKeyType() + " "
            + Base64.getEncoder().encodeToString(entry.getKeyEntry().getKeyData());
   }

   private static boolean isEmpty(String text) {
      return text == null || text.isEmpty();
   }
}
