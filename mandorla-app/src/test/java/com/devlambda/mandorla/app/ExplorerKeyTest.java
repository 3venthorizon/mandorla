package com.devlambda.mandorla.app;

import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ExplorerKeyTest {

   @Test
   void findsTheProgramOfACommand() {
      Path program = Path.of("C:/Program Files/Mandorla Commander/Mandorla Commander.exe");
      assertEquals(Optional.of(program), ExplorerKey.program("\"" + program + "\""));
      assertEquals(Optional.of(program), ExplorerKey.program("\"" + program + "\" \"%1\""));
      assertEquals(Optional.of(Path.of("C:/Tools/dopus.exe")), ExplorerKey.program("C:/Tools/dopus.exe /n"));
      assertEquals(Optional.empty(), ExplorerKey.program("\"\""));
      assertEquals(Optional.empty(), ExplorerKey.program(" "));
   }
}
