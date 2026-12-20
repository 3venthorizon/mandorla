package com.devlambda.mandorla.app;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;

class SingleInstanceTest {

   @TempDir
   Path folder;

   @Test
   void aLaterCopyAsksTheFirstAndQuits() throws Exception {
      CompletableFuture<Optional<String>> asked = new CompletableFuture<>();
      try (SingleInstance first = SingleInstance.claim(folder, Optional.empty()).orElseThrow()) {
         first.onRequest(asked::complete);
         assertEquals(Optional.empty(), SingleInstance.claim(folder, Optional.empty()));
         assertEquals(Optional.empty(), asked.get(5, TimeUnit.SECONDS));
      }
   }

   @Test
   void aLaterCopyPassesOnWhatItWasGiven() throws Exception {
      CompletableFuture<Optional<String>> asked = new CompletableFuture<>();
      try (SingleInstance first = SingleInstance.claim(folder, Optional.empty()).orElseThrow()) {
         first.onRequest(asked::complete);
         SingleInstance.claim(folder, Optional.of("/home/ünï/a b"));
         assertEquals(Optional.of("/home/ünï/a b"), asked.get(5, TimeUnit.SECONDS));
      }
   }

   @Test
   void theNextCopyIsFirstOnceTheFirstHasEnded() throws IOException {
      SingleInstance.claim(folder, Optional.empty()).orElseThrow().close();
      try (SingleInstance next = SingleInstance.claim(folder, Optional.empty()).orElseThrow()) {
         assertNotSame(SingleInstance.NONE, next);
      }
   }

   @Test
   void aSocketLeftByACrashIsReplaced() throws IOException {
      Files.writeString(folder.resolve("instance.socket"), "");
      try (SingleInstance first = SingleInstance.claim(folder, Optional.empty()).orElseThrow()) {
         assertNotSame(SingleInstance.NONE, first);
         assertEquals(Optional.empty(), SingleInstance.claim(folder, Optional.empty()));
      }
   }
}
