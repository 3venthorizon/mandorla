package com.devlambda.mandorla.app;

import com.devlambda.mandorla.ui.MandorlaApplication;

import javafx.application.Application;

/**
 * Process entry point.
 */
public final class Main {

   private Main() {
   }

   public static void main(String[] args) {
      Application.launch(MandorlaApplication.class, args);
   }
}
