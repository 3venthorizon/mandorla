import module java.base;

/// Renders the pictures of the README into `docs/images`, from sample folders that it builds and removes again. To
/// be run from the project folder, after any change to the look: `java packaging/Screenshots.java`.
///
/// The folders hold real sizes in sparse files, which take almost no room, and fixed times, so that the pictures come
/// out the same each run; dates shown relative to today ("3 weeks ago") move on with the calendar. On Windows the
/// folders are given a drive of their own with `subst`, so that the paths are short. The folder trees show this
/// computer's drives.
final class Screenshots {

   private static final boolean WINDOWS = System.getProperty("os.name").startsWith("Windows");
   private static final Path IMAGES = Path.of("docs/images").toAbsolutePath();
   private static final String DRIVE = "X:";
   private static final long KB = 1024;
   private static final long MB = 1024 * KB;
   /// Where a click turns on Subfolders and a drag picks the times on the Modified chart, in pixels of the window.
   private static final String SUBFOLDERS = "@1133:117";
   private static final String MODIFIED_RANGE = "@866:450>968:450";

   private final Map<Path, Instant> times = new LinkedHashMap<>();
   private long seed = 11;

   void main() throws Exception {
      if (!Files.exists(Path.of("packaging/Screenshots.java"))) {
         throw new IllegalStateException("Run this from the project folder");
      }
      Path folder = Files.createTempDirectory("mandorla-screenshots");
      try {
         build(folder);
         Path root = WINDOWS ? mount(folder) : folder;
         try {
            maven("-q", "install", "-DskipTests");
            shoot(root);
         } finally {
            if (WINDOWS) run(List.of("subst", DRIVE, "/D"));
         }
      } finally {
         delete(folder);
      }
   }

   private void shoot(Path root) throws Exception {
      String projects = root.resolve("Projects").toString();
      String backup = root.resolve("Backup").toString();
      String photos = root.resolve("Photos").toString();
      for (String theme : List.of("light", "dark")) {
         snapshot(theme, projects, backup, theme, "DOWN,DOWN,DOWN,DOWN,DOWN,DOWN,SPACE,SPACE");
         snapshot(theme, photos, projects, "statistics-" + theme,
               "F12,TAB,=jpg," + SUBFOLDERS + ",UNDEFINED," + MODIFIED_RANGE + ",UNDEFINED,UNDEFINED");
         snapshot(theme, projects, backup, "archive-" + theme, "Mod+G,TAB,DOWN,DOWN,DOWN,DOWN,ENTER,UNDEFINED");
      }
   }

   private static void snapshot(String theme, String left, String right, String name, String keys) throws Exception {
      String arguments = String.join(" ", "--left=" + left, "--right=" + right, "--theme=" + theme,
            "--active=left", "--keys=" + keys, "--snapshot=" + IMAGES.resolve(name + ".png"));
      maven("-q", "-pl", "mandorla-app", "javafx:run", "-Djavafx.args=" + arguments);
      System.out.println("Rendered " + name + ".png");
   }

   private void build(Path root) throws IOException {
      projects(root.resolve("Projects"));
      backup(root.resolve("Backup"));
      photos(root.resolve("Photos"));
      // Deepest first, so that setting the time of a file does not change that of its folder afterwards.
      List<Path> paths = new ArrayList<>(times.keySet());
      paths.sort(Comparator.comparingInt((Path p) -> p.toString().length()).reversed());
      Instant now = Instant.now();
      for (Path path : paths) {
         Instant modified = times.get(path);
         Instant accessed = modified.plus(Duration.ofSeconds((long) (random() * 120 * 86400)));
         FileTime created = FileTime.from(modified);
         Files.getFileAttributeView(path, BasicFileAttributeView.class)
               .setTimes(created, FileTime.from(accessed.isAfter(now) ? now : accessed), created);
      }
   }

   private void projects(Path folder) throws IOException {
      file(folder, "budget.xlsx", 86 * KB, "2026-12-19T10:12");
      file(folder, "family-tree.png", 2.3 * MB, "2026-09-03T18:40");
      file(folder, "Holiday photos Lisbon.zip", 46.0 * MB, "2026-10-12T21:05");
      file(folder, "Invoice 2026-11.pdf", 178 * KB, "2026-11-30T09:30");
      file(folder, "Invoice 2026-12.pdf", 172 * KB, "2026-12-18T09:15");
      file(folder, "meeting-recording.mp4", 298 * MB, "2026-12-11T15:02");
      file(folder, "notes.md", 4 * KB, "2026-12-20T22:41");
      file(folder, "Quarterly report.docx", 1.2 * MB, "2026-12-05T16:20");
      file(folder, "setup.sh", 2 * KB, "2026-08-14T11:00");
      file(folder, "garden-planner/beds.svg", 40 * KB, "2026-12-17T08:00");
      file(folder, "garden-planner/plan.md", 6 * KB, "2026-12-17T08:10");
      file(folder, "recipes/bread.md", 3 * KB, "2026-12-11T19:00");
      file(folder, "tax-2026/receipts.pdf", 900 * KB, "2026-12-11T12:00");
      folder(folder, "garden-planner", "2026-12-17T08:10");
      folder(folder, "recipes", "2026-12-11T19:00");
      folder(folder, "tax-2026", "2026-12-11T12:00");
      folder(folder, "", "2026-12-20T22:41");
   }

   private void backup(Path folder) throws IOException {
      file(folder, "budget.xlsx", 84 * KB, "2026-11-30T10:00");
      file(folder, "contacts.vcf", 31 * KB, "2026-07-22T12:00");
      file(folder, "Invoice 2026-10.pdf", 168 * KB, "2026-10-31T09:00");
      file(folder, "Quarterly report (draft).docx", 1.1 * MB, "2026-11-28T17:00");
      file(folder, "2026-12/budget.xlsx", 86 * KB, "2026-12-01T07:00");
      file(folder, "photos/garden.jpg", 3.1 * MB, "2026-12-01T07:00");
      documents(folder.resolve("Documents 2025.zip"));
      times.put(folder.resolve("Documents 2025.zip"), time("2026-01-05T18:30"));
      folder(folder, "2026-12", "2026-12-01T07:00");
      folder(folder, "photos", "2026-12-01T07:00");
      folder(folder, "", "2026-12-01T07:00");
   }

   /// A real zip, to be looked into. Its files are zeros, which take almost no room once compressed.
   private static void documents(Path file) throws IOException {
      Map<String, Long> entries = new LinkedHashMap<>();
      for (int month = 1; month <= 12; month++) {
         entries.put("Invoices/Invoice 2025-%02d.pdf".formatted(month), (160 + month * 3) * KB);
      }
      entries.put("Reports/Annual report 2025.docx", 1400 * KB);
      for (int quarter = 1; quarter <= 4; quarter++) {
         entries.put("Reports/Quarterly report Q" + quarter + ".docx", (1050 + quarter * 20) * KB);
      }
      entries.put("Taxes/Return 2025.pdf", 640 * KB);
      entries.put("Taxes/Receipts 2025.xlsx", 120 * KB);
      entries.put("budget 2025.xlsx", 92 * KB);
      entries.put("contacts.vcf", 29 * KB);
      entries.put("notes.md", 5 * KB);
      try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(file))) {
         int day = 0;
         for (Map.Entry<String, Long> entry : entries.entrySet()) {
            ZipEntry item = new ZipEntry(entry.getKey());
            item.setLastModifiedTime(FileTime.from(time("2025-01-20T10:00").plus(Duration.ofDays(day += 19))));
            zip.putNextEntry(item);
            zip.write(new byte[Math.toIntExact(entry.getValue())]);
            zip.closeEntry();
         }
      }
   }

   /// Photos of four years and a few trips.
   private void photos(Path folder) throws IOException {
      record Trip(String folder, String start, int count) {
      }
      List<Trip> trips = List.of(
            new Trip("2023/Cape Town", "2023-04-02", 60), new Trip("2023/Family", "2023-10-01", 25),
            new Trip("2024/Lisbon", "2024-05-10", 90), new Trip("2024/Garden", "2024-09-01", 30),
            new Trip("2025/Porto", "2025-06-14", 70), new Trip("2025/Family", "2025-12-20", 35),
            new Trip("2026/Kyoto", "2026-03-28", 110), new Trip("2026/Garden", "2026-08-01", 40),
            new Trip("2026/December", "2026-12-02", 45));
      int number = 1000;
      for (Trip trip : trips) {
         Instant start = time(trip.start() + "T09:00");
         int span = trip.folder().startsWith("2026/December") ? 18 : 20;
         for (int i = 0; i < trip.count(); i++) {
            Instant date = start.plusSeconds((long) (random() * span * 86400));
            double kind = random();
            String name = trip.folder() + "/" + (kind >= 0.88 && kind < 0.95 ? "VID_" : "IMG_") + ++number;
            if (kind < 0.62) file(folder, name + ".jpg", (2 + random() * 5) * MB, date);
            else if (kind < 0.78) file(folder, name + ".heic", (1.2 + random() * 2) * MB, date);
            else if (kind < 0.88) file(folder, name + ".dng", (20 + random() * 12) * MB, date);
            else if (kind < 0.95) file(folder, name + ".mp4", (15 + random() * 120) * MB, date);
            else file(folder, name + ".xmp", (4 + random() * 8) * KB, date);
         }
      }
      for (String year : List.of("2023", "2024", "2025", "2026")) {
         for (int i = 1; i <= 4; i++) {
            double size = (150 + random() * 600) * KB;
            Instant date = time(year + "-02-01T12:00").plusSeconds((long) (random() * 300 * 86400));
            file(folder, "%s/Screenshot %s-%02d.png".formatted(year, year, i), size, date);
         }
      }
      file(folder, "albums.md", 3 * KB, "2026-12-19T20:00");
   }

   private void file(Path folder, String name, double size, String time) throws IOException {
      file(folder, name, size, time(time));
   }

   private void file(Path folder, String name, double size, Instant time) throws IOException {
      Path file = folder.resolve(name);
      Files.createDirectories(file.getParent());
      long bytes = Math.round(size);
      try (FileChannel channel = FileChannel.open(file, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE,
            StandardOpenOption.SPARSE)) {
         if (bytes > 0) channel.write(ByteBuffer.wrap(new byte[1]), bytes - 1);
      }
      times.put(file, time);
   }

   private void folder(Path folder, String name, String time) throws IOException {
      times.put(Files.createDirectories(folder.resolve(name)), time(time));
   }

   private static Instant time(String local) {
      return LocalDateTime.parse(local).atZone(ZoneId.systemDefault()).toInstant();
   }

   /// The same numbers each run.
   private double random() {
      seed = seed * 16807 % 2147483647;
      return (double) seed / 2147483647;
   }

   private static Path mount(Path folder) throws Exception {
      if (Files.exists(Path.of(DRIVE + "\\"))) throw new IllegalStateException(DRIVE + " is taken: free it first");
      run(List.of("subst", DRIVE, folder.toString()));
      return Path.of(DRIVE + "\\");
   }

   private static void maven(String... arguments) throws Exception {
      List<String> command = new ArrayList<>(WINDOWS ? List.of("cmd", "/c", ".\\mvnw.cmd") : List.of("sh", "./mvnw"));
      command.addAll(List.of(arguments));
      run(command);
   }

   private static void run(List<String> command) throws Exception {
      int exit = new ProcessBuilder(command).inheritIO().start().waitFor();
      if (exit != 0) throw new IllegalStateException(command.getFirst() + " failed with exit code " + exit);
   }

   private static void delete(Path folder) throws IOException {
      try (Stream<Path> paths = Files.walk(folder)) {
         List<Path> deepestFirst = paths
               .sorted(Comparator.reverseOrder())
               .toList();
         for (Path path : deepestFirst) {
            Files.deleteIfExists(path);
         }
      }
   }
}
