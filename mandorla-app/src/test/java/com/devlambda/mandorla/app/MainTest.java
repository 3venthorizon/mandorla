package com.devlambda.mandorla.app;

import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MainTest {

   @Test
   void opensTheFirstArgumentThatIsNoOption() {
      Path folder = Path.of("some folder").toAbsolutePath();
      assertEquals(Optional.of(folder.toString()), Main.opened(List.of("--theme=dark", "some folder", "other")));
      assertEquals(Optional.of(folder.toString()), Main.opened(List.of(folder.toUri().toString())));
      assertEquals(Optional.empty(), Main.opened(List.of("--left=x")));
      assertEquals(Optional.empty(), Main.opened(List.of("file:relative")));
   }
}
