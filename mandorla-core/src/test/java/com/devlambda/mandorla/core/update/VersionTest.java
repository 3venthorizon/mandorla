package com.devlambda.mandorla.core.update;

import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VersionTest {

   @Test
   void comparesPartsAsNumbers() {
      assertTrue(version("1.10.0").isNewerThan(version("1.9.0")));
      assertTrue(version("2.0").isNewerThan(version("1.99.99")));
      assertFalse(version("1.1.1").isNewerThan(version("1.1.1")));
      assertFalse(version("1.1").isNewerThan(version("1.1.0")));
      assertFalse(version("1.1.0").isNewerThan(version("1.1.56")));
   }

   @Test
   void readsTagsAndRejectsOtherText() {
      assertEquals("1.2.3", version("v1.2.3").toString());
      assertEquals(Optional.empty(), Version.parse("1.2-SNAPSHOT"));
      assertEquals(Optional.empty(), Version.parse(""));
      assertEquals(Optional.empty(), Version.parse("99999999999"));
   }

   private static Version version(String text) {
      return Version.parse(text).orElseThrow();
   }
}
