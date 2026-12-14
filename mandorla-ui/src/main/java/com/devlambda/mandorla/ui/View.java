package com.devlambda.mandorla.ui;

import javafx.scene.Node;

/// A region of the window, built from models. Any implementation can stand in for another of the same model.
@FunctionalInterface
public interface View {

   Node node();
}
