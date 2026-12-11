package com.devlambda.mandorla.ui;

import java.net.URL;
import java.util.List;

import com.devlambda.mandorla.core.AppInfo;

import javafx.application.Application;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

/**
 * JavaFX application shell. Currently an empty window with the base and light stylesheets applied.
 */
public class MandorlaApplication extends Application {

   private static final List<String> STYLESHEETS = List.of("css/base.css", "css/light.css");
   private static final double WIDTH = 1200;
   private static final double HEIGHT = 720;

   public MandorlaApplication() {
   }

   @Override
   public void start(Stage stage) {
      StackPane root = new StackPane(new Label(AppInfo.NAME));
      Scene scene = new Scene(root, WIDTH, HEIGHT);

      for (String stylesheet : STYLESHEETS) {
         URL resource = getClass().getResource(stylesheet);
         scene.getStylesheets().add(resource.toExternalForm());
      }

      stage.setTitle(AppInfo.NAME);
      stage.setScene(scene);
      stage.show();
   }
}
