package com.devlambda.mandorla.app;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;

import java.lang.foreign.Arena;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

@EnabledOnOs(OS.WINDOWS)
class WindowsArgumentsTest {

   @Test
   void keepsNamesInAnyScript() throws Throwable {
      try (Arena arena = Arena.ofConfined()) {
         String line = "\"C:\\Some Folder\\app.exe\" \"D:\\Папка 日本\" C:\\";
         assertEquals(List.of("C:\\Some Folder\\app.exe", "D:\\Папка 日本", "C:\\"),
               WindowsArguments.split(arena.allocateFrom(line, StandardCharsets.UTF_16LE)));
      }
   }
}
