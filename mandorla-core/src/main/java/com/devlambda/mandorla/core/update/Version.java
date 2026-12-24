package com.devlambda.mandorla.core.update;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/// A release number such as `1.2.3`. Parts compare as numbers, so 1.10 comes after 1.9.
public record Version(List<Integer> parts) implements Comparable<Version> {

   public Version {
      parts = List.copyOf(parts);
   }

   /// Also takes tags, such as `v1.2.3`.
   public static Optional<Version> parse(String text) {
      String bare = text.strip().startsWith("v") ? text.strip().substring(1) : text.strip();
      if (!bare.matches("\\d+(\\.\\d+)*")) return Optional.empty();
      List<Integer> parts = new ArrayList<>();
      try {
         for (String part : bare.split("\\.")) {
            parts.add(Integer.parseInt(part));
         }
      } catch (NumberFormatException _) {
         return Optional.empty();
      }
      return Optional.of(new Version(parts));
   }

   public boolean isNewerThan(Version other) {
      return compareTo(other) > 0;
   }

   /// Missing parts count as 0: 1.2 is 1.2.0.
   @Override
   public int compareTo(Version other) {
      for (int i = 0; i < Math.max(parts.size(), other.parts.size()); i++) {
         int difference = Integer.compare(part(i), other.part(i));
         if (difference != 0) return difference;
      }
      return 0;
   }

   private int part(int index) {
      return index < parts.size() ? parts.get(index) : 0;
   }

   @Override
   public String toString() {
      return parts.stream()
            .map(String::valueOf)
            .collect(Collectors.joining("."));
   }
}
