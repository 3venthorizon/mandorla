package com.devlambda.mandorla.ui.icon;

import javafx.scene.Node;

/// Icons by key (the keys commands carry). Unknown keys return an empty node of the requested size.
@FunctionalInterface
public interface IconSet {

   Node icon(String key, double size);
}
