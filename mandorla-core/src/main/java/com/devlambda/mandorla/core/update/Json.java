package com.devlambda.mandorla.core.update;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/// Reads JSON into maps, lists, strings, numbers (`BigDecimal`), booleans and `null`: enough for what GitHub sends,
/// without a library.
final class Json {

   private final String text;
   private int at;

   private Json(String text) {
      this.text = text;
   }

   /// Throws `IllegalArgumentException` for anything that is not JSON.
   static Object parse(String text) {
      Json json = new Json(text);
      Object value = json.value();
      json.skipSpace();
      if (json.at != text.length()) throw json.error();
      return value;
   }

   private Object value() {
      skipSpace();
      if (at >= text.length()) throw error();
      char c = text.charAt(at);
      return switch (c) {
         case '{' -> object();
         case '[' -> array();
         case '"' -> string();
         case 't' -> word("true", Boolean.TRUE);
         case 'f' -> word("false", Boolean.FALSE);
         case 'n' -> word("null", null);
         default -> number();
      };
   }

   private Map<String, Object> object() {
      Map<String, Object> object = new LinkedHashMap<>();
      at++;
      skipSpace();
      if (take('}')) return object;
      do {
         skipSpace();
         if (!peek('"')) throw error();
         String key = string();
         skipSpace();
         expect(':');
         object.put(key, value());
         skipSpace();
      } while (take(','));
      expect('}');
      return object;
   }

   private List<Object> array() {
      List<Object> array = new ArrayList<>();
      at++;
      skipSpace();
      if (take(']')) return array;
      do {
         array.add(value());
         skipSpace();
      } while (take(','));
      expect(']');
      return array;
   }

   private String string() {
      StringBuilder out = new StringBuilder();
      at++;
      while (at < text.length()) {
         char c = text.charAt(at++);
         if (c == '"') return out.toString();
         if (c == '\\') out.append(escaped());
         else out.append(c);
      }
      throw error();
   }

   private char escaped() {
      if (at >= text.length()) throw error();
      char c = text.charAt(at++);
      return switch (c) {
         case '"', '\\', '/' -> c;
         case 'b' -> '\b';
         case 'f' -> '\f';
         case 'n' -> '\n';
         case 'r' -> '\r';
         case 't' -> '\t';
         case 'u' -> unicode();
         default -> throw error();
      };
   }

   private char unicode() {
      if (at + 4 > text.length()) throw error();
      try {
         char c = (char) Integer.parseInt(text.substring(at, at + 4), 16);
         at += 4;
         return c;
      } catch (NumberFormatException _) {
         throw error();
      }
   }

   private BigDecimal number() {
      int start = at;
      while (at < text.length() && "+-0123456789.eE".indexOf(text.charAt(at)) >= 0) {
         at++;
      }
      try {
         return new BigDecimal(text.substring(start, at));
      } catch (NumberFormatException _) {
         throw error();
      }
   }

   private Object word(String word, Object value) {
      if (!text.startsWith(word, at)) throw error();
      at += word.length();
      return value;
   }

   private void skipSpace() {
      while (at < text.length() && Character.isWhitespace(text.charAt(at))) {
         at++;
      }
   }

   private boolean peek(char c) {
      return at < text.length() && text.charAt(at) == c;
   }

   private boolean take(char c) {
      if (!peek(c)) return false;
      at++;
      return true;
   }

   private void expect(char c) {
      if (!take(c)) throw error();
   }

   private IllegalArgumentException error() {
      return new IllegalArgumentException("Not JSON at " + at);
   }
}
