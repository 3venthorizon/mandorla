package com.devlambda.mandorla.core.update;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.DoubleConsumer;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UpdatesTest {

   private static final URI LATEST = URI.create("https://example.test/latest");
   private static final URI EXE = URI.create("https://example.test/setup.exe");
   private static final URI SUMS = URI.create("https://example.test/SHA256SUMS");

   private static final DoubleConsumer IGNORED = p -> { };

   private final Map<URI, byte[]> web = new HashMap<>();
   private final Fetcher fetcher = this::fetch;

   @Test
   void readsGitHubsAnswer() throws Exception {
      web.put(LATEST, Updates.class.getResourceAsStream("latest.json").readAllBytes());
      Release release = updates("1.0.0", Installation.WINDOWS_INSTALLER).latest();
      assertEquals("1.1.1", release.version().toString());
      assertEquals(URI.create("https://github.com/3venthorizon/mandorla/releases/tag/v1.1.1"), release.page());
      assertTrue(release.notes().contains("portable zip"));
      Asset exe = release.asset("Mandorla-Commander-1.1.1.exe").orElseThrow();
      assertTrue(exe.size() > 1_000_000);
      assertTrue(release.asset(Updates.CHECKSUMS).isPresent());
   }

   @Test
   void offersOnlyANewerRelease() throws Exception {
      web.put(LATEST, Updates.class.getResourceAsStream("latest.json").readAllBytes());
      assertTrue(updates("1.1.0", Installation.OTHER).newer().isPresent());
      assertFalse(updates("1.1.1", Installation.OTHER).newer().isPresent());
      assertFalse(updates("1.1.56", Installation.OTHER).newer().isPresent());
   }

   @Test
   void unexpectedAnswersFailAsIo() {
      web.put(LATEST, "{\"tag_name\": \"nightly\"}".getBytes(StandardCharsets.UTF_8));
      assertThrows(IOException.class, () -> updates("1.0.0", Installation.OTHER).latest());
      web.put(LATEST, "<html>".getBytes(StandardCharsets.UTF_8));
      assertThrows(IOException.class, () -> updates("1.0.0", Installation.OTHER).latest());
   }

   @Test
   void onlyTheWindowsInstallationInstallsByItself() {
      Release release = release(List.of(new Asset("a.zip", EXE, 1), new Asset("a.exe", EXE, 1),
            new Asset(Updates.CHECKSUMS, SUMS, 1)));
      assertEquals("a.exe", updates("1.0.0", Installation.WINDOWS_INSTALLER).installer(release).orElseThrow().name());
      assertEquals(Optional.empty(), updates("1.0.0", Installation.OTHER).installer(release));
      Release unchecked = release(List.of(new Asset("a.exe", EXE, 1)));
      assertEquals(Optional.empty(), updates("1.0.0", Installation.WINDOWS_INSTALLER).installer(unchecked));
   }

   @Test
   void downloadsAndChecksTheInstaller() throws Exception {
      byte[] content = "installer".repeat(10_000).getBytes(StandardCharsets.UTF_8);
      web.put(EXE, content);
      web.put(SUMS, ("00  other.exe\n" + sha256(content) + " *setup.exe\n").getBytes(StandardCharsets.UTF_8));
      Asset exe = new Asset("setup.exe", EXE, content.length);
      List<Double> progress = new ArrayList<>();
      Path file = updates("1.0.0", Installation.WINDOWS_INSTALLER)
            .download(release(List.of(exe, new Asset(Updates.CHECKSUMS, SUMS, 1))), exe, progress::add);
      try {
         assertArrayEquals(content, Files.readAllBytes(file));
         assertEquals(1.0, progress.getLast());
      } finally {
         Files.delete(file);
         Files.delete(file.getParent());
      }
   }

   @Test
   void aDamagedDownloadIsDeleted() throws Exception {
      web.put(EXE, "changed".getBytes(StandardCharsets.UTF_8));
      web.put(SUMS, (sha256("original".getBytes(StandardCharsets.UTF_8)) + "  setup.exe\n")
            .getBytes(StandardCharsets.UTF_8));
      Asset exe = new Asset("setup.exe", EXE, 7);
      Release release = release(List.of(exe, new Asset(Updates.CHECKSUMS, SUMS, 1)));
      Path temp = Path.of(System.getProperty("java.io.tmpdir"));
      List<Path> before = updateFolders(temp);
      IOException e = assertThrows(IOException.class,
            () -> updates("1.0.0", Installation.WINDOWS_INSTALLER).download(release, exe, IGNORED));
      assertEquals("The download is damaged", e.getMessage());
      assertEquals(before, updateFolders(temp));
   }

   @Test
   void refusesFilesWithoutAChecksumOrWithAPathForName() {
      web.put(SUMS, "00  other.exe\n".getBytes(StandardCharsets.UTF_8));
      Asset exe = new Asset("setup.exe", EXE, 1);
      Asset sneaky = new Asset("..\\setup.exe", EXE, 1);
      Release release = release(List.of(exe, sneaky, new Asset(Updates.CHECKSUMS, SUMS, 1)));
      Updates updates = updates("1.0.0", Installation.WINDOWS_INSTALLER);
      assertThrows(IOException.class, () -> updates.download(release, exe, IGNORED));
      assertThrows(IOException.class, () -> updates.download(release, sneaky, IGNORED));
   }

   private Updates updates(String version, Installation installation) {
      return new Updates(fetcher, LATEST, Version.parse(version).orElseThrow(), installation);
   }

   private static Release release(List<Asset> assets) {
      return new Release(Version.parse("2.0.0").orElseThrow(), URI.create("https://example.test/"), "", assets);
   }

   private InputStream fetch(URI uri) throws IOException {
      byte[] content = web.get(uri);
      if (content == null) throw new FileNotFoundException(uri.toString());
      return new ByteArrayInputStream(content);
   }

   private static String sha256(byte[] content) throws Exception {
      return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
   }

   private static List<Path> updateFolders(Path temp) throws IOException {
      try (var listing = Files.list(temp)) {
         return listing
               .filter(p -> p.getFileName().toString().startsWith("mandorla-update"))
               .sorted()
               .toList();
      }
   }
}
