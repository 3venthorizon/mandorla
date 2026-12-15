package com.devlambda.mandorla.core.palette;

/// `icon` is a key into the UI's icon set; `shortcut` is empty if there is none.
public record PaletteItem(String label, String icon, String shortcut, Runnable action) {
}
