package com.devlambda.mandorla.core.command;

import java.util.Locale;

/**
 * A keyboard shortcut written with a logical modifier. {@code mod} stands for Ctrl, the Windows key or macOS Command
 * (whichever the user pressed). The key is a toolkit-neutral upper-case name: letters and digits as themselves,
 * otherwise the JavaFX key code name without underscores ({@code F5}, {@code TAB}, {@code BACKSPACE}, {@code PERIOD}).
 */
public record KeyBinding(boolean mod, boolean shift, boolean alt, String key) {

   public KeyBinding {
      key = key.toUpperCase(Locale.ROOT);
   }

   /**
    * Parses text such as {@code "F5"}, {@code "Mod+C"} or {@code "Mod+Shift+P"}; modifiers may come in any order.
    */
   public static KeyBinding parse(String text) {
      String[] parts = text.split("\\+");
      boolean mod = false;
      boolean shift = false;
      boolean alt = false;

      for (int i = 0; i < parts.length - 1; i++) {
         switch (parts[i].toLowerCase(Locale.ROOT)) {
            case "mod" -> mod = true;
            case "shift" -> shift = true;
            case "alt" -> alt = true;
            default -> throw new IllegalArgumentException("Unknown modifier '" + parts[i] + "' in '" + text + "'");
         }
      }

      return new KeyBinding(mod, shift, alt, parts[parts.length - 1]);
   }

   /** Display form, parseable by {@link #parse(String)}. */
   @Override
   public String toString() {
      return (mod ? "Mod+" : "") + (shift ? "Shift+" : "") + (alt ? "Alt+" : "") + key;
   }
}
