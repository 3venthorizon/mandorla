package com.devlambda.mandorla.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class AppInfoTest {

   @Test
   void nameIsMandorla() {
      assertEquals("Mandorla", AppInfo.NAME);
   }
}
