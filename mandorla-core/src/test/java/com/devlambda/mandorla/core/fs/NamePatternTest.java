package com.devlambda.mandorla.core.fs;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class NamePatternTest {

   @Test
   void starMatchesAnyRun() {
      NamePattern pattern = NamePattern.parse("*.txt");

      assertTrue(pattern.matches("notes.txt"));
      assertTrue(pattern.matches(".txt"));
      assertFalse(pattern.matches("notes.txt.bak"));
      assertFalse(pattern.matches("notes.md"));
   }

   @Test
   void questionMarkMatchesExactlyOneCharacter() {
      NamePattern pattern = NamePattern.parse("file?.log");

      assertTrue(pattern.matches("file1.log"));
      assertFalse(pattern.matches("file.log"));
      assertFalse(pattern.matches("file12.log"));
   }

   @Test
   void matchingIgnoresCase() {
      assertTrue(NamePattern.parse("*.TXT").matches("Notes.txt"));
   }

   @Test
   void regexCharactersAreLiteral() {
      NamePattern pattern = NamePattern.parse("a+b(1).txt");

      assertTrue(pattern.matches("a+b(1).txt"));
      assertFalse(pattern.matches("aab(1).txt"));
   }

   @Test
   void severalPatternsCanBeSeparatedBySemicolonCommaOrSpace() {
      NamePattern pattern = NamePattern.parse("*.txt; *.md,*.log");

      assertTrue(pattern.matches("a.txt"));
      assertTrue(pattern.matches("b.md"));
      assertTrue(pattern.matches("c.log"));
      assertFalse(pattern.matches("d.png"));
   }

   @Test
   void starDotStarMatchesNamesWithoutExtension() {
      assertTrue(NamePattern.parse("*.*").matches("Makefile"));
   }

   @Test
   void blankTextMatchesNothing() {
      NamePattern pattern = NamePattern.parse("   ");

      assertTrue(pattern.isEmpty());
      assertFalse(pattern.matches("anything"));
   }
}
