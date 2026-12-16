import module java.base;
import module java.net.http;

/// Builds `dist/Mandorla Commander-<version>.exe`, a Windows installer that brings its own Java. To be run from the
/// project folder: `java packaging/BuildInstaller.java`.
final class BuildInstaller {

   private static final String NAME = "Mandorla Commander";
   private static final String WIX =
         "https://github.com/wixtoolset/wix3/releases/download/wix3141rtm/wix314-binaries.zip";
   private static final String WIX_SHA256 = "6ac824e1642d6f7277d0ed7ea09411a508f6116ba6fae0aa5f2c7daa2ff43d31";
   /// Must never change: by it Windows recognizes the app as the same one when a newer version is installed.
   private static final String UPGRADE_ID = "c0d3f6a2-5b0e-4b7c-9a38-7d1f2e64b915";

   private static final Path DIST = Path.of("dist");
   private static final Path LICENSE = Path.of("LICENSE");
   private static final Path JAVAFX_LEGAL = Path.of("packaging/legal/javafx");
   private static final Path MODULES = Path.of("mandorla-app/target/installer-modules");
   private static final Path RESOURCES = Path.of("mandorla-app/target/installer-resources");
   private static final Path WIX_FOLDER = Path.of(".tools/wix314").toAbsolutePath();

   void main() throws Exception {
      if (!Files.exists(Path.of("packaging/BuildInstaller.java"))) {
         throw new IllegalStateException("Run this from the project folder");
      }
      checkJavaFxNotice();
      delete(DIST);
      delete(MODULES);
      collectModules();
      String version = version();
      List<String> common = List.of(Path.of(System.getProperty("java.home"), "bin", "jpackage").toString(),
            "--name", NAME, "--app-version", version, "--vendor", "Devlambda",
            "--description", NAME + " file manager", "--icon", "packaging/mandorla.ico", "--dest", DIST.toString());
      run(with(common, "--type", "app-image", "--module-path", MODULES.toString(),
            "--module", "com.devlambda.mandorla.app/com.devlambda.mandorla.app.Launcher",
            "--java-options", "--enable-native-access=javafx.graphics,com.devlambda.mandorla.app",
            "--jlink-options",
            "--strip-native-commands --strip-debug --no-man-pages --no-header-files --compress zip-6"));
      addLicenses(DIST.resolve(NAME, "app"));
      fetchWix();
      describeInstaller();
      run(with(common, "--type", "exe", "--app-image", DIST.resolve(NAME).toString(),
            "--win-per-user-install", "--win-dir-chooser", "--win-menu", "--win-shortcut-prompt",
            "--win-upgrade-uuid", UPGRADE_ID, "--resource-dir", RESOURCES.toString(),
            "--license-file", LICENSE.toString()));
      Path installer = DIST.resolve(NAME + "-" + version + ".exe");
      IO.println(installer.toAbsolutePath() + "  " + Files.size(installer) / 1024 / 1024 + " MB");
   }

   /// The JavaFX jars come without their license, unlike the Java runtime.
   private static void checkJavaFxNotice() throws IOException {
      String version = Files.readString(Path.of("pom.xml")).split("</?javafx.version>")[1];
      if (!Files.readString(JAVAFX_LEGAL.resolve("NOTICE")).contains("JavaFX " + version + " ")) {
         throw new IllegalStateException("Update " + JAVAFX_LEGAL + " to JavaFX " + version);
      }
   }

   /// They go into `app` because the installer clears that folder on upgrade.
   private static void addLicenses(Path app) throws IOException {
      Files.copy(LICENSE, app.resolve("LICENSE"));
      Path target = Files.createDirectories(app.resolve("legal", "javafx"));
      try (Stream<Path> files = Files.list(JAVAFX_LEGAL)) {
         for (Path file : files.toList()) {
            Files.copy(file, target.resolve(file.getFileName()));
         }
      }
   }

   private static void collectModules() throws Exception {
      run(List.of("cmd", "/c", ".\\mvnw.cmd", "-q", "package", "dependency:copy-dependencies",
            "-DincludeScope=runtime", "-DoutputDirectory=${project.build.directory}/installer-modules"));
      try (Stream<Path> jars = Files.list(Path.of("mandorla-app/target"))) {
         for (Path jar : jars.filter(j -> j.toString().endsWith(".jar")).toList()) {
            Files.copy(jar, MODULES.resolve(jar.getFileName()));
         }
      }
      // JavaFX also comes as jars without content, which only stand for the ones per operating system.
      try (Stream<Path> jars = Files.list(MODULES)) {
         for (Path jar : jars.toList()) {
            String name = jar.getFileName().toString();
            if (name.startsWith("javafx-") && !name.endsWith("-win.jar")) {
               Files.delete(jar);
            }
         }
      }
   }

   /// Windows only replaces an installed version by a higher one, so every commit counts as one.
   private static String version() throws Exception {
      String pom = Files.readString(Path.of("pom.xml"));
      String release = pom.substring(pom.indexOf("<version>") + 9).split("\\.\\d+(-SNAPSHOT)?</version>", 2)[0];
      Process git = new ProcessBuilder("git", "rev-list", "--count", "HEAD").start();
      return release + "." + new String(git.getInputStream().readAllBytes()).strip();
   }

   /// WiX is what jpackage makes Windows installers with.
   private static void fetchWix() throws Exception {
      if (Files.exists(WIX_FOLDER.resolve("candle.exe"))) {
         return;
      }
      byte[] zip;
      try (HttpClient client = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).build()) {
         HttpRequest request = HttpRequest.newBuilder(URI.create(WIX)).build();
         zip = client.send(request, HttpResponse.BodyHandlers.ofByteArray()).body();
      }
      String hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(zip));
      if (!hash.equals(WIX_SHA256)) {
         throw new IllegalStateException("The WiX download is not the expected file: " + hash);
      }
      try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(zip))) {
         for (ZipEntry entry = in.getNextEntry(); entry != null; entry = in.getNextEntry()) {
            Path file = WIX_FOLDER.resolve(entry.getName());
            if (!entry.isDirectory()) {
               Files.createDirectories(file.getParent());
               Files.copy(in, file);
            }
         }
      }
   }

   /// Adds our own part to the installer description of the jpackage in use, so that the rest stays up to date.
   private static void describeInstaller() throws IOException {
      String original = Files.readString(
            Path.of(URI.create("jrt:/jdk.jpackage/jdk/jpackage/internal/resources/main.wxs")));
      String part = Files.readString(Path.of("packaging/installer.wxi"));
      String changed = insertBefore(original, "    <UIRef Id=\"JpUI\"/>", part);
      changed = insertBefore(changed, "      <ComponentGroupRef Id=\"FragmentOsCondition\"/>",
            "      <ComponentRef Id=\"InstallFolder\"/>\n");
      Files.createDirectories(RESOURCES);
      Files.writeString(RESOURCES.resolve("main.wxs"), changed);
   }

   private static String insertBefore(String text, String place, String addition) {
      int index = text.indexOf(place);
      if (index < 0) {
         throw new IllegalStateException("This version of jpackage describes installers differently: " + place);
      }
      return text.substring(0, index) + addition + text.substring(index);
   }

   private static List<String> with(List<String> command, String... more) {
      return Stream.concat(command.stream(), Stream.of(more)).toList();
   }

   private static void run(List<String> command) throws Exception {
      ProcessBuilder builder = new ProcessBuilder(command).inheritIO();
      // Called `Path` by Windows but `PATH` by Git Bash, and a second one would hide the first.
      builder.environment().entrySet().stream()
            .filter(e -> e.getKey().equalsIgnoreCase("Path"))
            .forEach(e -> e.setValue(WIX_FOLDER + File.pathSeparator + e.getValue()));
      int exit = builder.start().waitFor();
      if (exit != 0) {
         throw new IllegalStateException(command.getFirst() + " failed with exit code " + exit);
      }
   }

   private static void delete(Path folder) throws IOException {
      if (!Files.exists(folder)) {
         return;
      }
      try (Stream<Path> files = Files.walk(folder)) {
         for (Path file : files.sorted(Comparator.reverseOrder()).toList()) {
            // jpackage makes its launcher read-only, which Windows does not delete.
            file.toFile().setWritable(true);
            Files.delete(file);
         }
      }
   }
}
