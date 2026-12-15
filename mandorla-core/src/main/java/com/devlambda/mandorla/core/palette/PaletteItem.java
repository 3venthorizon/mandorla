package com.devlambda.mandorla.core.palette;

/// `icon` is a key into the UI's icon set; `hint` is shown less prominently: a shortcut, or where a folder is.
public record PaletteItem(String label, String icon, String hint, Runnable action) {
}
