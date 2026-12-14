package com.devlambda.mandorla.core.panel;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class NaturalOrderTest {

   @Test
   void numbersCompareByValueAndCaseIsIgnored() {
      List<String> names = new ArrayList<>(List.of("file10", "File2", "file1", "file02b", "alpha"));
      names.sort(NaturalOrder.INSTANCE);
      assertEquals(List.of("alpha", "file1", "File2", "file02b", "file10"), names);
   }
}
