package com.devlambda.mandorla.ui.icon;

import javafx.scene.Node;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.SVGPath;

import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/// The stroke icons from the mockup, drawn on a 24-unit grid with absolute M/L/C/Z commands only.
/// Each node gets the style classes `icon` and `icon-<key>`; filled icons get `icon-filled` instead of a stroke.
public final class LineIcons implements IconSet {

   private static final Pattern NUMBER = Pattern.compile("-?\\d+(\\.\\d+)?");
   private static final Set<String> FILLED = Set.of("folder");
   /// The outline that every icon of a kind of file starts with.
   private static final String FILE = "M6 3 L14 3 L19 8 L19 21 L6 21 Z M14 3 L14 8 L19 8";
   private static final Map<String, String> PATHS = Map.ofEntries(
         Map.entry("arrowRight", "M4 12 L20 12 M14 6 L20 12 L14 18"),
         Map.entry("arrowLeft", "M20 12 L4 12 M10 6 L4 12 L10 18"),
         Map.entry("arrowUp", "M12 20 L12 4 M6 10 L12 4 L18 10"),
         Map.entry("copy", "M9 9 L20 9 L20 20 L9 20 Z M5 15 L4 15 L4 4 L15 4 L15 5"),
         Map.entry("move", "M6 4 L14 4 L18 8 L18 20 L6 20 Z"),
         Map.entry("folderPlus", "M3 6 L9 6 L11 8 L21 8 L21 19 L3 19 Z M12 11 L12 16 M9.5 13.5 L14.5 13.5"),
         Map.entry("rename", "M4 20 L8 20 L19 9 L15 5 L4 16 Z M13 7 L17 11"),
         Map.entry("trash", "M4 7 L20 7 M9 7 L9 4 L15 4 L15 7 M6 7 L7 20 L17 20 L18 7"),
         Map.entry("swap", "M4 8 L20 8 M16 4 L20 8 L16 12 M20 16 L4 16 M8 12 L4 16 L8 20"),
         Map.entry("mirror", "M3 5 L10 5 L10 19 L3 19 Z M14 5 L21 5 L21 19 L14 19 Z"),
         Map.entry("invert", "M3 3 L11 3 L11 11 L3 11 Z M5 7 L6.5 8.5 L9 5.5 M13 13 L21 13 L21 21 L13 21 Z "
               + "M14 7 L20 7 M17.5 4.5 L20 7 L17.5 9.5 M10 17 L4 17 M6.5 14.5 L4 17 L6.5 19.5"),
         Map.entry("compare", "M12 3 L12 21 M4 8 L9 8 M4 12 L9 12 M15 8 L20 8 M15 16 L20 16"),
         Map.entry("view", "M2 12 C5 6 19 6 22 12 C19 18 5 18 2 12 Z M12 9.5 C13.4 9.5 14.5 10.6 14.5 12 "
               + "C14.5 13.4 13.4 14.5 12 14.5 C10.6 14.5 9.5 13.4 9.5 12 C9.5 10.6 10.6 9.5 12 9.5 Z"),
         Map.entry("eye", "M2 12 C5 6 19 6 22 12 C19 18 5 18 2 12 Z"),
         Map.entry("edit", "M12 4 L5 4 L5 19 L20 19 L20 12 M17 3 L21 7 L13 15 L9 15 L9 11 Z"),
         Map.entry("terminal", "M4 7 L9 12 L4 17 M12 18 L20 18"),
         Map.entry("search", "M10.5 4 C14.1 4 17 6.9 17 10.5 C17 14.1 14.1 17 10.5 17 C6.9 17 4 14.1 4 10.5 "
               + "C4 6.9 6.9 4 10.5 4 Z M15.5 15.5 L20 20"),
         Map.entry("refresh", "M20 12 C20 16.4 16.4 20 12 20 C7.6 20 4 16.4 4 12 C4 7.6 7.6 4 12 4 "
               + "C14.8 4 17.2 5.4 18.6 7.6 M19 3 L19 8 L14 8"),
         Map.entry("lock", "M6 11 L18 11 L18 20 L6 20 Z M8.5 11 L8.5 8 C8.5 5.8 10 4 12 4 C14 4 15.5 5.8 15.5 8 "
               + "L15.5 11"),
         Map.entry("undo", "M9 5 L4 10 L9 15 M4 10 L14 10 C17.3 10 20 12.2 20 15 C20 17.8 17.3 20 14 20 L10 20"),
         Map.entry("chevRight", "M9 6 L15 12 L9 18"),
         Map.entry("chevDown", "M6 9 L12 15 L18 9"),
         Map.entry("folder", "M3 5 L9 5 L11 7 L21 7 L21 19 L3 19 Z"),
         Map.entry("file", FILE),
         Map.entry("file-picture", FILE + " M8.5 18.5 L11.5 14 L13.5 16.5 L15 15 L16.5 18.5 Z M10 11 L10.2 11"),
         Map.entry("file-video", FILE + " M10.5 12 L15.5 15 L10.5 18 Z"),
         Map.entry("file-audio", FILE + " M11 18 L11 12 L16 11 L16 17 M11 18 C11 18.6 10.6 19 10 19 "
               + "C9.4 19 9 18.6 9 18 C9 17.4 9.4 17 10 17 C10.6 17 11 17.4 11 18 Z M16 17 C16 17.6 15.6 18 15 18 "
               + "C14.4 18 14 17.6 14 17 C14 16.4 14.4 16 15 16 C15.6 16 16 16.4 16 17 Z"),
         Map.entry("file-archive", FILE + " M11 5 L12 5 M11 7.5 L12 7.5 M11 10 L12 10 M10.5 13 L12.5 13 "
               + "L12.5 16.5 L10.5 16.5 Z"),
         Map.entry("file-document", FILE + " M9 11.5 L13 11.5 M9 15 L16 15 M9 18 L16 18"),
         Map.entry("file-sheet", FILE + " M8.5 12 L16.5 12 M8.5 15.25 L16.5 15.25 M8.5 18.5 L16.5 18.5 "
               + "M12.5 12 L12.5 18.5"),
         Map.entry("file-slides", FILE + " M12.5 11 L12.5 15 L16.5 15 C16.5 17.2 14.7 19 12.5 19 "
               + "C10.3 19 8.5 17.2 8.5 15 C8.5 12.8 10.3 11 12.5 11 Z"),
         Map.entry("file-pdf", FILE + " M10 11 L15 11 L15 19 L12.5 17 L10 19 Z"),
         Map.entry("file-code", FILE + " M10.5 12 L8.5 14.75 L10.5 17.5 M14.5 12 L16.5 14.75 L14.5 17.5"),
         Map.entry("file-text", FILE + " M9 12 L16 12 M9 15 L16 15 M9 18 L13 18"),
         Map.entry("file-program", FILE + " M13.5 10.5 L10.5 15 L14 15 L11.5 19.5"),
         Map.entry("info", "M12 4 C16.4 4 20 7.6 20 12 C20 16.4 16.4 20 12 20 C7.6 20 4 16.4 4 12 C4 7.6 7.6 4 12 4 Z "
               + "M12 11 L12 16 M12 8 L12 8.2"),
         Map.entry("drive", "M3 14 L21 14 L21 19 L3 19 Z M5 14 L8 5 L16 5 L19 14"),
         Map.entry("server", "M4 4 L20 4 L20 11 L4 11 Z M4 13 L20 13 L20 20 L4 20 Z M7.5 7.5 L8 7.5 M7.5 16.5 L8 16.5"),
         Map.entry("sliders", "M4 6 L20 6 M4 12 L20 12 M4 18 L20 18 M8 4 L8 8 M15 10 L15 14 M10 16 L10 20"),
         Map.entry("screen", "M3 5 L21 5 L21 16 L3 16 Z M12 16 L12 20 M8 20 L16 20"),
         Map.entry("chart", "M4 20 L20 20 M7 16 L7 11 M12 16 L12 5 M17 16 L17 9"),
         Map.entry("groups", "M4 5 L12 5 M8 9 L20 9 M8 12.5 L20 12.5 M4 16.5 L12 16.5 M8 20 L20 20"),
         Map.entry("properties", "M9 6 L20 6 M9 12 L20 12 M9 18 L20 18 M4.5 6 L5 6 M4.5 12 L5 12 M4.5 18 L5 18"),
         Map.entry("sun", "M12 8 C14.2 8 16 9.8 16 12 C16 14.2 14.2 16 12 16 C9.8 16 8 14.2 8 12 C8 9.8 9.8 8 12 8 Z "
               + "M12 2.5 L12 5 M12 19 L12 21.5 M2.5 12 L5 12 M19 12 L21.5 12 M5.3 5.3 L7 7 M17 17 L18.7 18.7 "
               + "M5.3 18.7 L7 17 M17 7 L18.7 5.3"),
         Map.entry("moon", "M20 14 C18.8 14.6 17.4 15 16 15 C11.6 15 8.5 11.9 8.5 7.8 C8.5 6.4 8.9 5.1 9.6 4 "
               + "C6.3 5 4 8 4 11.8 C4 16.6 7.8 20 12.3 20 C15.8 20 18.8 17.6 20 14 Z"),
         Map.entry("warning", "M12 4 L21 20 L3 20 Z M12 10 L12 14.5 M12 17 L12 17.2"),
         Map.entry("download", "M12 4 L12 15 M7 10 L12 15 L17 10 M4 19 L20 19"),
         Map.entry("star", "M12 3.5 L14.6 9 L20.6 9.7 L16.2 13.8 L17.4 19.8 L12 16.8 L6.6 19.8 L7.8 13.8 "
               + "L3.4 9.7 L9.4 9 Z"),
         Map.entry("clock", "M12 4 C16.4 4 20 7.6 20 12 C20 16.4 16.4 20 12 20 C7.6 20 4 16.4 4 12 "
               + "C4 7.6 7.6 4 12 4 Z M12 8 L12 12 L15 14"),
         Map.entry("close", "M6 6 L18 18 M18 6 L6 18"),
         Map.entry("fullScreen", "M14 10 L20 4 M15 4 L20 4 L20 9 M10 10 L4 4 M9 4 L4 4 L4 9 M14 14 L20 20 "
               + "M20 15 L20 20 L15 20 M10 14 L4 20 M4 15 L4 20 L9 20"),
         Map.entry("exitFullScreen", "M4 4 L10 10 M10 5 L10 10 L5 10 M20 4 L14 10 M14 5 L14 10 L19 10 "
               + "M4 20 L10 14 M5 14 L10 14 L10 19 M20 20 L14 14 M19 14 L14 14 L14 19"),
         Map.entry("check", "M5 12 L10 17 L19 7"));

   @Override
   public Node icon(String key, double size) {
      StackPane box = new StackPane();
      box.getStyleClass().add("icon-box");
      box.setMinSize(size, size);
      box.setPrefSize(size, size);
      box.setMaxSize(size, size);
      String data = PATHS.get(key);
      if (data != null) {
         SVGPath path = new SVGPath();
         path.setContent(scale(data, size / 24));
         path.getStyleClass().addAll(FILLED.contains(key) ? "icon-filled" : "icon", "icon-" + key);
         box.getChildren().add(path);
      }
      return box;
   }

   /// Scales the numbers rather than the node, so stroke widths in CSS stay true at every size.
   private static String scale(String data, double factor) {
      Matcher matcher = NUMBER.matcher(data);
      StringBuilder out = new StringBuilder();
      while (matcher.find()) {
         double value = Double.parseDouble(matcher.group()) * factor;
         matcher.appendReplacement(out, String.valueOf(Math.round(value * 100) / 100.0));
      }
      matcher.appendTail(out);
      return out.toString();
   }
}
