package com.devlambda.mandorla.sftp;

import org.apache.sshd.common.NamedResource;
import org.apache.sshd.common.config.keys.FilePasswordProvider;
import org.apache.sshd.common.config.keys.writer.openssh.OpenSSHKeyEncryptionContext;
import org.apache.sshd.common.config.keys.writer.openssh.OpenSSHKeyPairResourceWriter;
import org.apache.sshd.common.session.SessionContext;
import org.apache.sshd.common.util.security.SecurityUtils;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.AccessDeniedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Optional;

/// The keys in the user's `.ssh` folder: our own, and those that `ssh` uses by default.
final class KeyFiles {

   static final String OWN = "id_ed25519_mandorla";

   private static final List<String> USUAL = List.of("id_ed25519", "id_ecdsa", "id_rsa");
   private static final String COMMENT = "mandorla";

   private final Path folder;
   /// Our own one, once its passphrase was given.
   private volatile KeyPair unlocked;

   KeyFiles(Path folder) {
      this.folder = folder;
   }

   boolean hasOwn() {
      return Files.exists(folder.resolve(OWN));
   }

   /// Empty while it is locked.
   Optional<KeyPair> own() {
      return Optional.ofNullable(unlocked).or(() -> load(OWN, FilePasswordProvider.EMPTY));
   }

   /// Returns whether the passphrase was right.
   boolean unlock(String passphrase) {
      unlocked = load(OWN, FilePasswordProvider.of(passphrase)).orElse(null);
      return unlocked != null;
   }

   /// All that can be used without asking, our own first. Servers allow only a few attempts.
   List<KeyPair> ready() {
      List<KeyPair> keys = new ArrayList<>(
            own().stream()
                  .toList());
      USUAL.forEach(name -> load(name, FilePasswordProvider.EMPTY).ifPresent(keys::add));
      return keys;
   }

   /// Any file, chosen by the user. Empty if it is protected and this is not its passphrase.
   static Optional<KeyPair> read(Path file, Optional<String> passphrase) throws IOException {
      if (!Files.isRegularFile(file)) throw new IOException("There is no key file " + file);
      Passphrase given = new Passphrase(passphrase.orElse(null));
      Optional<KeyPair> key;
      try {
         key = parse(file, given);
      } catch (AccessDeniedException e) {
         throw new IOException("The key file " + file + " may not be read", e);
      } catch (IOException | GeneralSecurityException | RuntimeException e) {
         if (given.needed) return Optional.empty();
         throw new IOException(notAKey(file), e);
      }
      if (key.isEmpty() && !given.needed) throw new IOException(notAKey(file));
      return key;
   }

   private static String notAKey(Path file) {
      return file.getFileName() + " is not a private key that SSH can use";
   }

   KeyPair create(Optional<String> passphrase) throws IOException {
      try {
         KeyPair key = SecurityUtils.getKeyPairGenerator("Ed25519").generateKeyPair();
         ByteArrayOutputStream secret = new ByteArrayOutputStream();
         OpenSSHKeyPairResourceWriter.INSTANCE.writePrivateKey(key, COMMENT,
               passphrase.map(KeyFiles::encryption).orElse(null), secret);
         TextFile.createSecret(folder.resolve(OWN), secret.toByteArray());
         TextFile.append(folder.resolve(OWN + ".pub"), publicLine(key));
         unlocked = key;
         return key;
      } catch (GeneralSecurityException e) {
         throw new IOException("The key could not be made", e);
      }
   }

   /// As it goes into `authorized_keys`.
   static String publicLine(KeyPair key) throws IOException {
      try {
         ByteArrayOutputStream line = new ByteArrayOutputStream();
         OpenSSHKeyPairResourceWriter.INSTANCE.writePublicKey(key.getPublic(), COMMENT, line);
         return line.toString(StandardCharsets.UTF_8).strip();
      } catch (GeneralSecurityException e) {
         throw new IOException("The key could not be read", e);
      }
   }

   private static OpenSSHKeyEncryptionContext encryption(String passphrase) {
      OpenSSHKeyEncryptionContext context = new OpenSSHKeyEncryptionContext();
      context.setCipherName("AES");
      context.setCipherType("256");
      context.setPassword(passphrase);
      return context;
   }

   /// Empty if there is none, or it cannot be read with this passphrase.
   private Optional<KeyPair> load(String name, FilePasswordProvider passphrase) {
      Path file = folder.resolve(name);
      if (!Files.isRegularFile(file)) return Optional.empty();
      try {
         return parse(file, passphrase);
      } catch (IOException | GeneralSecurityException | RuntimeException e) {
         return Optional.empty();
      }
   }

   private static Optional<KeyPair> parse(Path file, FilePasswordProvider passphrase)
         throws IOException, GeneralSecurityException {
      NamedResource name = NamedResource.ofName(file.getFileName().toString());
      try (InputStream in = Files.newInputStream(file)) {
         Iterable<KeyPair> keys = SecurityUtils.loadKeyPairIdentities(null, name, in, passphrase);
         Iterator<KeyPair> all = keys == null ? List.<KeyPair>of().iterator() : keys.iterator();
         return all.hasNext() ? Optional.of(all.next()) : Optional.empty();
      }
   }

   /// Also tells whether the file asked for one.
   private static final class Passphrase implements FilePasswordProvider {

      private final String text;
      private boolean needed;

      Passphrase(String text) {
         this.text = text;
      }

      @Override
      public String getPassword(SessionContext session, NamedResource file, int attempt) {
         needed = true;
         return text;
      }
   }
}
