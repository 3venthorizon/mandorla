package com.devlambda.mandorla.core.update;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class JsonTest {

   @Test
   void readsNestedValues() {
      String text = " {\"a\": [1, -2.5e1, true, false, null], \"b\": {\"c\": \"x\\\"\\n\\u00e9\\/\"}, \"d\": {}}";
      Object json = Json.parse(text);
      Map<String, Object> expected = Map.of(
            "a", Arrays.asList(new BigDecimal("1"), new BigDecimal("-2.5e1"), true, false, null),
            "b", Map.of("c", "x\"\né/"), "d", Map.of());
      assertEquals(expected, json);
      assertEquals(List.of(), Json.parse("[]"));
   }

   @Test
   void rejectsBrokenText() {
      for (String broken : List.of("", "{", "[1,]", "{\"a\" 1}", "\"open", "tru", "{} x", "\"\\u12\"", "{1: 2}")) {
         assertThrows(IllegalArgumentException.class, () -> Json.parse(broken), broken);
      }
   }
}
