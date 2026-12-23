package com.devlambda.mandorla.core.fs;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/// What a file is, told by its extension; the order is that of the groups by type.
public enum FileKind {
   FOLDER("folder", "Folders"),
   PICTURE("file-picture", "Pictures"),
   VIDEO("file-video", "Videos"),
   AUDIO("file-audio", "Music"),
   ARCHIVE("file-archive", "Archives"),
   DOCUMENT("file-document", "Documents"),
   SPREADSHEET("file-sheet", "Spreadsheets"),
   SLIDES("file-slides", "Presentations"),
   PDF("file-pdf", "PDF"),
   CODE("file-code", "Code"),
   TEXT("file-text", "Text"),
   PROGRAM("file-program", "Programs"),
   FILE("file", "Other files");

   private static final Map<String, FileKind> BY_EXTENSION = new HashMap<>();

   static {
      put(PICTURE, "jpg", "jpeg", "png", "gif", "bmp", "webp", "tif", "tiff", "heic", "heif", "avif", "svg", "ico",
            "psd", "raw", "dng", "cr2", "cr3", "nef", "arw", "orf", "rw2");
      put(VIDEO, "mp4", "m4v", "mkv", "mov", "avi", "wmv", "webm", "mpg", "mpeg", "flv", "3gp");
      put(AUDIO, "mp3", "wav", "flac", "ogg", "oga", "m4a", "aac", "wma", "opus", "aiff", "aif", "mid", "midi");
      put(DOCUMENT, "doc", "docx", "odt", "rtf", "pages", "epub");
      put(SPREADSHEET, "xls", "xlsx", "xlsm", "ods", "numbers", "csv", "tsv");
      put(SLIDES, "ppt", "pptx", "odp", "key");
      put(PDF, "pdf");
      put(CODE, "java", "kt", "kts", "scala", "groovy", "gradle", "js", "mjs", "cjs", "jsx", "ts", "tsx", "py",
            "rb", "php", "pl", "lua", "dart", "go", "rs", "c", "h", "cc", "cpp", "hpp", "cs", "swift", "m", "mm", "r",
            "sh", "bash", "zsh", "ps1", "psm1", "bat", "cmd", "sql", "html", "htm", "css", "scss", "less", "vue",
            "xml", "xsd", "json", "yaml", "yml", "toml");
      put(TEXT, "txt", "text", "md", "markdown", "rst", "log", "ini", "cfg", "conf", "properties", "env");
      put(PROGRAM, "exe", "msi", "msix", "dll", "so", "dylib", "appimage", "deb", "rpm", "apk", "dmg", "pkg",
            "flatpak", "snap");
   }

   private final String icon;
   private final String label;

   FileKind(String icon, String label) {
      this.icon = icon;
      this.label = label;
   }

   /// The key of its icon in the icon set.
   public String icon() {
      return icon;
   }

   /// What a group of them is called: `Pictures`.
   public String label() {
      return label;
   }

   public static FileKind of(FileEntry entry) {
      return entry.directory() ? FOLDER : ofName(entry.name());
   }

   public static FileKind ofName(String name) {
      if (ArchiveFormat.of(name).isPresent()) return ARCHIVE;
      return BY_EXTENSION.getOrDefault(extension(name), FILE);
   }

   /// Lower case, without the dot; empty for `README` and `.gitignore`.
   public static String extension(String name) {
      int dot = name.lastIndexOf('.');
      return dot > 0 && dot < name.length() - 1 ? name.substring(dot + 1).toLowerCase(Locale.ROOT) : "";
   }

   private static void put(FileKind kind, String... extensions) {
      Set.of(extensions).forEach(e -> BY_EXTENSION.put(e, kind));
   }
}
