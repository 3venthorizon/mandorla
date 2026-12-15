package com.devlambda.mandorla.core.command;

import java.util.Locale;

/// `key` is a key name such as `F5`, `TAB` or `A` (the JavaFX `KeyCode` constant names).
/// `mod` is the logical modifier: Ctrl, the Windows key or Command, whichever the user pressed.
public record KeyChord(String key, boolean mod, boolean shift, boolean alt) {

   /// Parses `"Mod+Shift+P"`; parts are case-insensitive and separated by `+`.
   public static KeyChord parse(String text) {
      boolean mod = false;
      boolean shift = false;
      boolean alt = false;
      String key = null;
      for (String part : text.split("\\+")) {
         switch (part.trim().toLowerCase(Locale.ROOT)) {
            case "mod", "ctrl", "cmd" -> mod = true;
            case "shift" -> shift = true;
            case "alt" -> alt = true;
            default -> key = part.trim().toUpperCase(Locale.ROOT);
         }
      }
      if (key == null) {
         throw new IllegalArgumentException("No key in chord: " + text);
      }
      return new KeyChord(key, mod, shift, alt);
   }

   public String display() {
      StringBuilder text = new StringBuilder();
      if (mod) text.append("Ctrl+");
      if (alt) text.append("Alt+");
      if (shift) text.append("Shift+");
      return text.append(displayKey()).toString();
   }

   private String displayKey() {
      return switch (key) {
         case "BACK_SPACE" -> "Backspace";
         case "PERIOD" -> ".";
         case "COMMA" -> ",";
         case "UP" -> "↑";
         case "DOWN" -> "↓";
         case "LEFT" -> "←";
         case "RIGHT" -> "→";
         default -> key.length() == 1 ? key : key.charAt(0) + key.substring(1).toLowerCase(Locale.ROOT);
      };
   }
}
