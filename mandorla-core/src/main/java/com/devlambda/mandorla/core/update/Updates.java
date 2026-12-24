package com.devlambda.mandorla.core.update;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.DigestOutputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.DoubleConsumer;

/// Finds out whether GitHub has a newer release than the one running, and downloads its installer.
/// The methods that reach GitHub block: call them on a background thread.
public final class Updates {

   public static final URI LATEST = URI.create("https://api.github.com/repos/3venthorizon/mandorla/releases/latest");
   /// Lists the SHA-256 of every other file of a release.
   static final String CHECKSUMS = "SHA256SUMS";

   private final Fetcher fetcher;
   private final URI latest;
   private final Version current;
   private final Installation installation;

   /// `latest` answers as GitHub's latest release does: drafts and prereleases are left out.
   public Updates(Fetcher fetcher, URI latest, Version current, Installation installation) {
      this.fetcher = fetcher;
      this.latest = latest;
      this.current = current;
      this.installation = installation;
   }

   public Version current() {
      return current;
   }

   /// The latest release, if it is newer than the one running.
   public Optional<Release> newer() throws IOException {
      Release release = latest();
      return release.version().isNewerThan(current) ? Optional.of(release) : Optional.empty();
   }

   /// What this copy can install by itself. Without one, the user updates from the release's page.
   public Optional<Asset> installer(Release release) {
      boolean checkable = release.asset(CHECKSUMS).isPresent();
      if (installation != Installation.WINDOWS_INSTALLER || !checkable) return Optional.empty();
      return release.assets().stream()
            .filter(a -> a.name().endsWith(".exe"))
            .findFirst();
   }

   /// Downloads `asset` into a folder of its own and checks it against the release's checksums. A damaged download is
   /// deleted. `progress` gets the share done, from 0 to 1.
   public Path download(Release release, Asset asset, DoubleConsumer progress) throws IOException {
      // The name becomes a file name.
      if (!asset.name().matches("[\\w.-]+")) throw new IOException("The release has a file named " + asset.name());
      String expected = checksum(release, asset.name());
      Path folder = Files.createTempDirectory("mandorla-update");
      Path file = folder.resolve(asset.name());
      MessageDigest sha = sha256();
      try (InputStream in = fetcher.open(asset.url());
            OutputStream out = new DigestOutputStream(Files.newOutputStream(file), sha)) {
         copy(in, out, asset.size(), progress);
      } catch (IOException e) {
         delete(folder, file);
         throw e;
      }
      if (!HexFormat.of().formatHex(sha.digest()).equalsIgnoreCase(expected)) {
         delete(folder, file);
         throw new IOException("The download is damaged");
      }
      return file;
   }

   Release latest() throws IOException {
      String text = read(latest);
      try {
         return release(Json.parse(text));
      } catch (IllegalArgumentException | ClassCastException _) {
         throw new IOException("GitHub sent something unexpected");
      }
   }

   private static Release release(Object json) {
      Map<?, ?> release = (Map<?, ?>) json;
      String tag = text(release, "tag_name");
      Version version = Version.parse(tag).orElseThrow(() -> new IllegalArgumentException("Tag " + tag));
      List<Asset> assets = new ArrayList<>();
      if (release.get("assets") instanceof List<?> items) {
         for (Object item : items) {
            Map<?, ?> asset = (Map<?, ?>) item;
            long size = asset.get("size") instanceof BigDecimal number ? number.longValue() : -1;
            assets.add(new Asset(text(asset, "name"), URI.create(text(asset, "browser_download_url")), size));
         }
      }
      String notes = release.get("body") instanceof String body ? body : "";
      return new Release(version, URI.create(text(release, "html_url")), notes, assets);
   }

   private static String text(Map<?, ?> object, String key) {
      if (object.get(key) instanceof String text) return text;
      throw new IllegalArgumentException("No " + key);
   }

   private String checksum(Release release, String name) throws IOException {
      Asset sums = release.asset(CHECKSUMS).orElseThrow(() -> new IOException("The release has no checksums"));
      List<String> lines = read(sums.url()).lines()
            .toList();
      for (String line : lines) {
         // `sha256sum` writes `HASH  NAME`, or `HASH *NAME` for files it read as binary.
         String[] parts = line.strip().split("\\s+\\*?", 2);
         if (parts.length == 2 && parts[1].equals(name)) return parts[0];
      }
      throw new IOException("The release has no checksum for " + name);
   }

   private String read(URI uri) throws IOException {
      try (InputStream in = fetcher.open(uri)) {
         return new String(in.readAllBytes(), StandardCharsets.UTF_8);
      }
   }

   private static void copy(InputStream in, OutputStream out, long size, DoubleConsumer progress)
         throws IOException {
      byte[] buffer = new byte[64 * 1024];
      long done = 0;
      for (int read = in.read(buffer); read >= 0; read = in.read(buffer)) {
         out.write(buffer, 0, read);
         done += read;
         if (size > 0) progress.accept(Math.min(1, (double) done / size));
      }
   }

   private static MessageDigest sha256() {
      try {
         return MessageDigest.getInstance("SHA-256");
      } catch (NoSuchAlgorithmException e) {
         // Every Java has it.
         throw new IllegalStateException(e);
      }
   }

   private static void delete(Path folder, Path file) throws IOException {
      Files.deleteIfExists(file);
      Files.deleteIfExists(folder);
   }
}
