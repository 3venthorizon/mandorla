package com.devlambda.mandorla.sftp;

import com.devlambda.mandorla.core.server.KeySetup;
import com.devlambda.mandorla.core.server.Server;
import com.devlambda.mandorla.core.server.Servers;
import com.devlambda.mandorla.core.server.SignIn;
import org.apache.sshd.common.config.keys.KeyUtils;

import java.io.IOException;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.PublicKey;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ConcurrentHashMap;

/// Servers over SFTP. Keys and known servers are in the `.ssh` folder, where `ssh` has them too.
public final class SftpServers implements Servers, KeySetup, AutoCloseable {

   private final HostKeys hostKeys;
   private final KeyFiles keys;
   private final Map<Server, RemoteFileSystem> systems = new ConcurrentHashMap<>();

   /// `folder` is the user's `.ssh` folder.
   public SftpServers(Path folder) {
      hostKeys = new HostKeys(folder.resolve("known_hosts"));
      keys = new KeyFiles(folder);
   }

   @Override
   public Connected connect(Server server, SignIn questions) throws IOException {
      RemoteFileSystem files = systems.computeIfAbsent(server,
            s -> new RemoteFileSystem(s, new SshConnection(s, hostKeys)));
      boolean byPassword = !files.connection().isOpen() && !opensWithKey(files, questions);
      if (byPassword) askPassword(files, questions);
      return new Connected(server, new RemoteFileSource(files, () -> name(server)),
            files.realPath(files.getPath(".")), byPassword);
   }

   @Override
   public void disconnect(Server server) {
      RemoteFileSystem files = systems.get(server);
      if (files != null) files.connection().close();
   }

   @Override
   public boolean hasKey() {
      return keys.hasOwn();
   }

   @Override
   public void setUpKey(Server server, Optional<String> passphrase) throws IOException {
      RemoteFileSystem files = systems.get(server);
      KeyPair key;
      if (keys.hasOwn()) {
         key = keys.own().orElseThrow(
               () -> new IOException("It is protected. Connect again and enter its passphrase first"));
      } else {
         key = keys.create(passphrase);
      }
      String line = KeyFiles.publicLine(key);
      Path accepted = files.realPath(files.getPath(".")).resolve(".ssh").resolve("authorized_keys");
      if (!TextFile.lines(accepted).contains(line)) TextFile.append(accepted, line);
      Credentials credentials = Credentials.of(List.of(key));
      SshConnection trial = new SshConnection(server, hostKeys);
      try {
         trial.open(credentials);
      } catch (SignInRefusedException e) {
         throw new IOException("The server does not accept it", e);
      } finally {
         trial.close();
      }
      files.connection().replaceCredentials(credentials);
   }

   @Override
   public void close() {
      systems.values().forEach(RemoteFileSystem::close);
   }

   private boolean opensWithKey(RemoteFileSystem files, SignIn questions) throws IOException {
      Optional<Path> chosen = questions.keyFile(files.server());
      if (chosen.isPresent() && opensWith(chosen.get(), files, questions)) return true;
      if (opens(files, Credentials.of(keys.ready()), questions)) return true;
      if (!keys.hasOwn() || keys.own().isPresent() || !unlocks(questions)) return false;
      List<KeyPair> unlocked = keys.own().stream()
            .toList();
      return opens(files, Credentials.of(unlocked), questions);
   }

   private boolean opensWith(Path keyFile, RemoteFileSystem files, SignIn questions) throws IOException {
      Optional<KeyPair> key = KeyFiles.read(keyFile, Optional.empty());
      boolean again = false;
      while (key.isEmpty()) {
         Optional<String> passphrase = questions.passphrase(keyFile.getFileName().toString(), again);
         if (passphrase.isEmpty()) return false;
         key = KeyFiles.read(keyFile, passphrase);
         again = true;
      }
      return opens(files, Credentials.of(List.of(key.get())), questions);
   }

   private boolean unlocks(SignIn questions) {
      Optional<String> passphrase = questions.passphrase(KeyFiles.OWN, false);
      while (passphrase.isPresent() && !keys.unlock(passphrase.get())) {
         passphrase = questions.passphrase(KeyFiles.OWN, true);
      }
      return passphrase.isPresent();
   }

   private void askPassword(RemoteFileSystem files, SignIn questions) throws IOException {
      boolean again = false;
      while (!opens(files, Credentials.of(password(files, questions, again)), questions)) {
         again = true;
      }
   }

   private static String password(RemoteFileSystem files, SignIn questions, boolean again) {
      Optional<String> password = questions.password(files.server(), again);
      if (password.isEmpty()) {
         files.connection().close();
         throw new CancellationException();
      }
      return password.get();
   }

   /// False if the server refuses the credentials.
   private boolean opens(RemoteFileSystem files, Credentials credentials, SignIn questions) throws IOException {
      try {
         files.connection().open(credentials);
         return true;
      } catch (SignInRefusedException e) {
         return false;
      } catch (ServerKeyException e) {
         PublicKey key = e.unknownKey().orElseThrow(() -> e);
         if (!questions.trusts(files.server(), KeyUtils.getFingerPrint(key))) throw new CancellationException();
         hostKeys.add(files.server(), key);
         return opens(files, credentials, questions);
      }
   }

   /// The host is enough, unless it is connected more than once.
   private String name(Server server) {
      long same = systems.values().stream()
            .filter(f -> f.server().host().equals(server.host()) && f.connection().isOpen())
            .count();
      return same > 1 ? server.toString() : server.host();
   }
}
