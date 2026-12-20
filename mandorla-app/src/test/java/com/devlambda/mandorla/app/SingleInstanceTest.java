package com.devlambda.mandorla.app;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SingleInstanceTest {

   @TempDir
   Path folder;

   @Test
   void aLaterCopyAsksTheFirstAndQuits() throws Exception {
      CountDownLatch asked = new CountDownLatch(1);
      try (SingleInstance first = SingleInstance.claim(folder).orElseThrow()) {
         first.onRequest(asked::countDown);
         assertEquals(Optional.empty(), SingleInstance.claim(folder));
         assertTrue(asked.await(5, TimeUnit.SECONDS));
      }
   }

   @Test
   void theNextCopyIsFirstOnceTheFirstHasEnded() throws IOException {
      SingleInstance.claim(folder).orElseThrow().close();
      try (SingleInstance next = SingleInstance.claim(folder).orElseThrow()) {
         assertTrue(next != SingleInstance.NONE);
      }
   }

   @Test
   void aSocketLeftByACrashIsReplaced() throws IOException {
      Files.writeString(folder.resolve("instance.socket"), "");
      try (SingleInstance first = SingleInstance.claim(folder).orElseThrow()) {
         assertTrue(first != SingleInstance.NONE);
         assertEquals(Optional.empty(), SingleInstance.claim(folder));
      }
   }
}
