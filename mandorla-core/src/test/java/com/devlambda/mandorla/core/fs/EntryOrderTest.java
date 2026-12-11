package com.devlambda.mandorla.core.fs;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

class EntryOrderTest {

   @Test
   void naturalOrderComparesNumbersByValue() {
      List<String> names = List.of("file10", "file2", "File1", "file02");

      List<String> sorted = names.stream().sorted(EntryOrder::compareNatural).toList();

      // file02 and file2 have the same numeric value; the plain string comparison breaks the tie.
      assertEquals(List.of("File1", "file02", "file2", "file10"), sorted);
   }

   @Test
   void naturalOrderIgnoresCase() {
      assertTrue(EntryOrder.compareNatural("apple", "Banana") < 0);
      assertTrue(EntryOrder.compareNatural("Banana", "apple") > 0);
   }

   @Test
   void identicalNamesCompareEqual() {
      assertEquals(0, EntryOrder.compareNatural("same", "same"));
   }

   @Test
   void caseOnlyDifferenceStillHasAStableOrder() {
      assertTrue(EntryOrder.compareNatural("a", "A") != 0);
      assertEquals(-EntryOrder.compareNatural("a", "A"), EntryOrder.compareNatural("A", "a"));
   }

   @Test
   void prefixSortsBeforeLongerName() {
      assertTrue(EntryOrder.compareNatural("file", "file1") < 0);
   }
}
