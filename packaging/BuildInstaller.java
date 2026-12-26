import module java.base;
import module java.net.http;

/// Builds the installers, each of which brings its own Java, into `dist`. To be run from the project folder:
///
/// - `java packaging/BuildInstaller.java`: for the operating system it runs on. Windows gets an `.exe` and a
///   `.zip` that runs where it is unpacked, Linux a `.deb`, an `.rpm` and a `.tar.gz`.
/// - `java packaging/BuildInstaller.java linux`: the ones for Linux from any system, in a Podman container.
final class BuildInstaller {

   private static final String NAME = "Mandorla Commander";
   /// Of the command, the package and its folder in `/opt`.
   private static final String LINUX_NAME = "mandorla";
   private static final String WIX =
         "https://github.com/wixtoolset/wix3/releases/download/wix3141rtm/wix314-binaries.zip";
   private static final String WIX_SHA256 = "6ac824e1642d6f7277d0ed7ea09411a508f6116ba6fae0aa5f2c7daa2ff43d31";
   /// Must never change: by it Windows recognizes the app as the same one when a newer version is installed.
   private static final String UPGRADE_ID = "c0d3f6a2-5b0e-4b7c-9a38-7d1f2e64b915";

   private static final boolean WINDOWS = System.getProperty("os.name").startsWith("Windows");
   private static final Path DIST = Path.of("dist");
   private static final Path LICENSE = Path.of("LICENSE");
   /// Starts the app on Windows where its unsigned launcher is refused.
   private static final Path SCRIPT = Path.of("packaging/launch.cmd");
   /// Notices of libraries whose jars lack them, in a folder named as the jar before its version.
   private static final Path LEGAL = Path.of("packaging/legal");
   private static final Path JAVAFX_LEGAL = LEGAL.resolve("javafx");
   private static final Path DESCRIPTORS = Path.of("packaging/modules");
   private static final Path LINUX = Path.of("packaging/linux");
   private static final Path LINUX_ICON =
         Path.of("mandorla-app/src/main/resources/com/devlambda/mandorla/app/icon/256.png");
   private static final Path MODULES = Path.of("mandorla-app/target/installer-modules");
   private static final Path RESOURCES = Path.of("mandorla-app/target/installer-resources");
   private static final Path WIX_FOLDER = Path.of(".tools/wix314").toAbsolutePath();

   void main(String[] arguments) throws Exception {
      if (!Files.exists(Path.of("packaging/BuildInstaller.java"))) {
         throw new IllegalStateException("Run this from the project folder");
      }
      if (arguments.length > 0 && !arguments[0].equals("linux")) {
         throw new IllegalArgumentException("Unknown target: " + arguments[0]);
      }
      checkJavaFxNotice();
      Files.createDirectories(DIST);
      if (arguments.length > 0) buildInContainer();
      else if (WINDOWS) buildForWindows();
      else if (isLinux()) buildForLinux();
      else throw new IllegalStateException("There is no installer for this operating system");
   }

   private static boolean isLinux() {
      return System.getProperty("os.name").equals("Linux");
   }

   private static void buildForWindows() throws Exception {
      deleteResults(".exe");
      deleteResults(".zip");
      String version = version();
      List<String> common = common(NAME, version, Path.of("packaging/mandorla.ico"));
      Path image = buildImage(common, NAME);
      addLicenses(image.resolve("app"));
      Path script = Files.copy(SCRIPT, image.resolve(NAME + ".cmd"));
      zip(image, DIST.resolve(NAME + "-" + version + "-portable.zip"));
      // Only the zip needs the script, and the Java commands it starts: the installer is unsigned already, and once
      // it runs, so does the launcher. Without them, the installer is as --strip-native-commands would make it.
      Files.delete(script);
      try (Stream<Path> commands = Files.list(image.resolve("runtime", "bin"))) {
         List<Path> programs = commands
               .filter(c -> c.toString().endsWith(".exe"))
               .toList();
         for (Path command : programs) {
            Files.delete(command);
         }
      }
      fetchWix();
      describeInstaller();
      run(with(common, "--type", "exe", "--app-image", image.toString(),
            "--win-per-user-install", "--win-dir-chooser", "--win-menu", "--win-shortcut-prompt",
            "--win-upgrade-uuid", UPGRADE_ID, "--resource-dir", RESOURCES.toString(),
            "--license-file", LICENSE.toString()));
      report(".exe");
      report(".zip");
   }

   /// For those who may not or would rather not install: unpacked anywhere, the folder runs as it is.
   private static void zip(Path folder, Path zip) throws IOException {
      try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(zip));
           Stream<Path> files = Files.walk(folder)) {
         List<Path> sorted = files
               .filter(Files::isRegularFile)
               .sorted()
               .toList();
         for (Path file : sorted) {
            String name = folder.getFileName().resolve(folder.relativize(file)).toString().replace('\\', '/');
            out.putNextEntry(new ZipEntry(name));
            Files.copy(file, out);
            out.closeEntry();
         }
      }
   }

   private static void buildForLinux() throws Exception {
      for (String type : List.of(".deb", ".rpm", ".tar.gz")) {
         deleteResults(type);
      }
      String version = version();
      List<String> common = common(LINUX_NAME, version, LINUX_ICON);
      Path image = buildImage(common, LINUX_NAME);
      addLicenses(image.resolve("lib", "app"));
      describeLinuxPackages();
      // JavaFX unpacks its libraries when it starts, so jpackage does not see what they need.
      linuxPackage(common, image, "deb",
            "libgtk-3-0, libgl1, libxtst6, libxxf86vm1, libglib2.0-bin, libsecret-tools, xdg-utils");
      linuxPackage(common, image, "rpm", "gtk3, libglvnd-glx, libXtst, libXxf86vm, glib2, libsecret, xdg-utils",
            "--linux-rpm-license-type", "MIT");
      run(List.of("tar", "-C", DIST.toString(), "--owner=0", "--group=0", "-czf",
            DIST.resolve(LINUX_NAME + "-" + version + "-linux-x64.tar.gz").toString(), LINUX_NAME));
      for (String type : List.of(".deb", ".rpm", ".tar.gz")) {
         report(type);
      }
   }

   private static void linuxPackage(List<String> common, Path image, String type, String needs, String... more)
         throws Exception {
      run(with(with(common, "--type", type, "--app-image", image.toString(), "--linux-package-name", LINUX_NAME,
            "--linux-shortcut", "--linux-menu-group", "System;FileTools;FileManager;",
            "--linux-package-deps", needs, "--resource-dir", RESOURCES.toString(),
            "--license-file", LICENSE.toString()), more));
   }

   /// Debian's setup fails where no program with a menu entry was ever installed, such as on WSL.
   private static void describeLinuxPackages() throws IOException {
      String setup = jpackageResource("template.postinst");
      Files.createDirectories(RESOURCES);
      Files.writeString(RESOURCES.resolve("postinst"),
            insertBefore(setup, "DESKTOP_COMMANDS_INSTALL",
                  "mkdir -p /usr/share/applications /usr/share/desktop-directories\n"));
      Files.copy(LINUX.resolve("mandorla.desktop"), RESOURCES.resolve("mandorla.desktop"),
            StandardCopyOption.REPLACE_EXISTING);
   }

   /// The container works on a copy, so that its build leaves the one of this system alone.
   private static void buildInContainer() throws Exception {
      run(List.of("podman", "build", "--tag", "mandorla-linux-build", LINUX.toString()));
      run(List.of("podman", "run", "--rm", "--volume", Path.of("").toAbsolutePath() + ":/source:ro",
            "--volume", DIST.toAbsolutePath() + ":/dist", "--volume", "mandorla-maven:/root/.m2",
            "mandorla-linux-build"));
   }

   private static List<String> common(String name, String version, Path icon) {
      return List.of(tool("jpackage"),
            "--name", name, "--app-version", version, "--vendor", "DevLambda",
            "--description", NAME + " file manager", "--icon", icon.toString(), "--dest", DIST.toString());
   }

   /// The app with its own Java, ready to run.
   private static Path buildImage(List<String> common, String name) throws Exception {
      Path image = DIST.resolve(name);
      delete(image);
      delete(MODULES);
      collectModules();
      describeModule("org.apache.sshd.osgi", "sshd-osgi-");
      describeModule("org.apache.sshd.sftp", "sshd-sftp-");
      run(with(common, "--type", "app-image", "--module-path", MODULES.toString(),
            "--module", "com.devlambda.mandorla.app/com.devlambda.mandorla.app.Launcher",
            "--java-options", "--enable-native-access=javafx.graphics,com.devlambda.mandorla.app",
            // The script of the Windows zip starts javaw.exe; buildForWindows takes it away for the installer.
            "--jlink-options", (WINDOWS ? "" : "--strip-native-commands ") + "--strip-debug --no-man-pages --no-header-files --compress zip-6"
                  // Bouncy Castle is signed, which a Java runtime cannot keep.
                  + " --ignore-signing-information"));
      return image;
   }

   /// The JavaFX jars come without their license, unlike the Java runtime.
   private static void checkJavaFxNotice() throws IOException {
      String version = Files.readString(Path.of("pom.xml")).split("</?javafx.version>")[1];
      if (!Files.readString(JAVAFX_LEGAL.resolve("NOTICE")).contains("JavaFX " + version + " ")) {
         throw new IllegalStateException("Update " + JAVAFX_LEGAL + " to JavaFX " + version);
      }
   }

   /// They go into `app` because the Windows installer clears that folder on upgrade.
   private static void addLicenses(Path app) throws IOException {
      Files.copy(LICENSE, app.resolve("LICENSE"));
      Path target = Files.createDirectories(app.resolve("legal", "javafx"));
      try (Stream<Path> files = Files.list(JAVAFX_LEGAL)) {
         List<Path> listed = files.toList();
         for (Path file : listed) {
            Files.copy(file, target.resolve(file.getFileName()));
         }
      }
      for (Path jar : modules("")) {
         String name = jar.getFileName().toString();
         if (!name.startsWith("javafx-") && !name.startsWith("mandorla-")) {
            copyLicense(jar, app.resolve("legal", name.replace(".jar", "")));
         }
      }
   }

   private static void copyLicense(Path jar, Path target) throws IOException {
      try (FileSystem files = FileSystems.newFileSystem(jar);
            Stream<Path> found = Files.list(files.getPath("META-INF"))) {
         List<Path> licenses = found
               .filter(f -> f.getFileName().toString().matches("(LICENSE|NOTICE).*"))
               .toList();
         for (Path file : licenses) {
            Files.createDirectories(target);
            Files.copy(file, target.resolve(file.getFileName().toString()));
         }
      }
      Path kept = LEGAL.resolve(jar.getFileName().toString().replaceFirst("-[0-9][^-]*\\.jar$", ""));
      if (!Files.exists(target) && Files.isDirectory(kept)) {
         Files.createDirectories(target);
         try (Stream<Path> files = Files.list(kept)) {
            List<Path> listed = files.toList();
            for (Path file : listed) {
               Files.copy(file, target.resolve(file.getFileName().toString()));
            }
         }
      }
      if (!Files.exists(target)) throw new IllegalStateException(jar + " has no license");
   }

   private static List<Path> modules(String start) throws IOException {
      try (Stream<Path> jars = Files.list(MODULES)) {
         return jars
               .filter(j -> j.getFileName().toString().startsWith(start))
               .toList();
      }
   }

   /// Adds our descriptor to a jar that comes without one, which a Java runtime cannot be made from.
   private static void describeModule(String module, String jarName) throws Exception {
      Path jar = modules(jarName).getFirst();
      Path compiled = Files.createDirectories(RESOURCES.resolve(module));
      run(List.of(tool("javac"), "--module-path", MODULES.toString(), "--patch-module", module + "=" + jar,
            "-Xlint:-module", "-d", compiled.toString(),
            DESCRIPTORS.resolve(module, "module-info.java").toString()));
      run(List.of(tool("jar"), "--update", "--file", jar.toString(), "-C", compiled.toString(),
            "module-info.class"));
   }

   private static String tool(String name) {
      return Path.of(System.getProperty("java.home"), "bin", name).toString();
   }

   private static void collectModules() throws Exception {
      run(with(WINDOWS ? List.of("cmd", "/c", ".\\mvnw.cmd") : List.of("sh", "./mvnw"),
            "-q", "package", "dependency:copy-dependencies",
            "-DincludeScope=runtime", "-DoutputDirectory=${project.build.directory}/installer-modules"));
      try (Stream<Path> jars = Files.list(Path.of("mandorla-app/target"))) {
         List<Path> built = jars
               .filter(j -> j.toString().endsWith(".jar"))
               .toList();
         for (Path jar : built) {
            Files.copy(jar, MODULES.resolve(jar.getFileName()));
         }
      }
      // JavaFX also comes as jars without content, which only stand for the ones per operating system.
      String system = WINDOWS ? "-win.jar" : "-linux.jar";
      for (Path jar : modules("javafx-")) {
         if (!jar.toString().endsWith(system)) Files.delete(jar);
      }
   }

   /// A tag such as `v1.0.0` on the commit makes it that release. Otherwise every commit counts as a version, because
   /// an installed one is only replaced by a higher one.
   private static String version() throws Exception {
      Optional<String> tag = git("tag", "--points-at", "HEAD").lines()
            .filter(t -> t.matches("v\\d+\\.\\d+\\.\\d+"))
            .findFirst();
      if (tag.isPresent()) return tag.get().substring(1);
      String pom = Files.readString(Path.of("pom.xml"));
      String release = pom.substring(pom.indexOf("<version>") + 9).split("\\.\\d+(-SNAPSHOT)?</version>", 2)[0];
      return release + "." + git("rev-list", "--count", "HEAD");
   }

   private static String git(String... arguments) throws Exception {
      Process git = new ProcessBuilder(with(List.of("git"), arguments))
            .redirectError(ProcessBuilder.Redirect.INHERIT).start();
      String answer = new String(git.getInputStream().readAllBytes()).strip();
      if (git.waitFor() != 0) throw new IllegalStateException("Git does not tell the version");
      return answer;
   }

   /// WiX is what jpackage makes Windows installers with.
   private static void fetchWix() throws Exception {
      if (Files.exists(WIX_FOLDER.resolve("candle.exe"))) return;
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
      String original = jpackageResource("main.wxs");
      String part = Files.readString(Path.of("packaging/installer.wxi"));
      String changed = insertBefore(original, "    <UIRef Id=\"JpUI\"/>", part);
      changed = insertBefore(changed, "      <ComponentGroupRef Id=\"FragmentOsCondition\"/>",
            "      <ComponentRef Id=\"InstallFolder\"/>\n");
      Files.createDirectories(RESOURCES);
      Files.writeString(RESOURCES.resolve("main.wxs"), changed);
      String dialog = "ShortcutPromptDlg.wxs";
      Files.writeString(RESOURCES.resolve(dialog), withWinE(jpackageResource(dialog)));
   }

   /// A checkbox for Win+E below that for the Start menu, which is the only one, at 140, as the desktop shortcut is
   /// not offered. `installer.wxi` does the rest.
   private static String withWinE(String dialog) {
      return insertBefore(dialog, "        <Control Id=\"Next\"", """
                    <Control Type="CheckBox" X="20" Width="300" Height="17" CheckBoxValue="1" Id="OpenWithWinE"
                             Y="180" Property="WINEOPENSAPP" Text="Open [ProductName] with Win+E"/>
            """);
   }

   private static String jpackageResource(String name) throws IOException {
      return Files.readString(Path.of(URI.create("jrt:/jdk.jpackage/jdk/jpackage/internal/resources/" + name)));
   }

   private static String insertBefore(String text, String place, String addition) {
      int index = text.indexOf(place);
      if (index < 0) {
         throw new IllegalStateException("This version of jpackage describes installers differently: " + place);
      }
      return text.substring(0, index) + addition + text.substring(index);
   }

   private static List<String> with(List<String> command, String... more) {
      return Stream.concat(command.stream(), Stream.of(more))
            .toList();
   }

   private static void run(List<String> command) throws Exception {
      ProcessBuilder builder = new ProcessBuilder(command).inheritIO();
      if (WINDOWS) {
         // Called `Path` by Windows but `PATH` by Git Bash, and a second one would hide the first.
         builder.environment().entrySet().stream()
               .filter(e -> e.getKey().equalsIgnoreCase("Path"))
               .forEach(e -> e.setValue(WIX_FOLDER + File.pathSeparator + e.getValue()));
      }
      int exit = builder.start().waitFor();
      if (exit != 0) throw new IllegalStateException(command.getFirst() + " failed with exit code " + exit);
   }

   private static List<Path> results(String type) throws IOException {
      try (Stream<Path> files = Files.list(DIST)) {
         return files
               .filter(f -> f.toString().endsWith(type))
               .toList();
      }
   }

   private static void deleteResults(String type) throws IOException {
      for (Path file : results(type)) {
         delete(file);
      }
   }

   private static void report(String type) throws IOException {
      for (Path file : results(type)) {
         IO.println(file.toAbsolutePath() + "  " + Files.size(file) / 1024 / 1024 + " MB");
      }
   }

   private static void delete(Path path) throws IOException {
      if (!Files.exists(path)) return;
      try (Stream<Path> files = Files.walk(path)) {
         List<Path> deepestFirst = files
               .sorted(Comparator.reverseOrder())
               .toList();
         for (Path file : deepestFirst) {
            // jpackage makes its launcher and installer read-only, which Windows does not delete.
            file.toFile().setWritable(true);
            Files.delete(file);
         }
      }
   }
}
