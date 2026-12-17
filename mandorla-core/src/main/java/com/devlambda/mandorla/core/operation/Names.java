package com.devlambda.mandorla.core.operation;

import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.Optional;

public final class Names {

   private static final Optional<String> NOT_ALLOWED = Optional.of("This name is not allowed");

   private Names() {
   }

   /// What stops `name` from being an entry directly inside `directory`, if anything.
   public static Optional<String> problem(Path directory, String name) {
      if (name.isBlank()) return Optional.of("Enter a name");
      // Windows drops a trailing dot, so the entry would end up with another name than the one typed.
      if (name.endsWith(".")) return NOT_ALLOWED;
      try {
         return isDirect(directory, name) ? Optional.empty() : NOT_ALLOWED;
      } catch (InvalidPathException e) {
         return NOT_ALLOWED;
      }
   }

   /// Catches separators and, on Windows, drive-relative names such as `C:x`.
   static boolean isDirect(Path directory, String name) {
      Path path = directory.resolve(name);
      return !"..".equals(name) && directory.equals(path.getParent()) && name.equals(path.getFileName().toString());
   }

   /// `photo.png` → `photo (2).png`, counting up to the first unused name.
   static Path unused(Path path) {
      String name = path.getFileName().toString();
      int dot = Files.isDirectory(path) ? -1 : name.lastIndexOf('.');
      String stem = dot > 0 ? name.substring(0, dot) : name;
      String extension = dot > 0 ? name.substring(dot) : "";
      int number = 2;
      Path candidate = path;
      while (Files.exists(candidate, LinkOption.NOFOLLOW_LINKS)) {
         candidate = path.resolveSibling(stem + " (" + number++ + ")" + extension);
      }
      return candidate;
   }
}
