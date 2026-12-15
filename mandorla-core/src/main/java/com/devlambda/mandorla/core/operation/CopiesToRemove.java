package com.devlambda.mandorla.core.operation;

import com.devlambda.mandorla.core.operation.Step.Copied;
import com.devlambda.mandorla.core.operation.Step.Created;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/// What undoing a copy may remove: copies that nobody touched since and whose original still exists.
/// A folder is removed as a whole only if everything in it may go.
final class CopiesToRemove {

   private final Map<Path, Copied> copies = new HashMap<>();
   private final Set<Path> folders = new HashSet<>();
   private final List<Path> removable = new ArrayList<>();
   private final Map<Path, String> kept = new LinkedHashMap<>();

   CopiesToRemove(Job copy) {
      List<Path> created = new ArrayList<>();
      for (Step step : copy.steps()) {
         if (step instanceof Copied copied) {
            copies.put(copied.to(), copied);
            created.add(copied.to());
         } else if (step instanceof Created folder) {
            folders.add(folder.folder());
            created.add(folder.folder());
         }
      }
      created.stream()
            .filter(p -> !folders.contains(p.getParent()))
            .filter(p -> Files.exists(p, LinkOption.NOFOLLOW_LINKS))
            .forEach(p -> sort(p, removable));
      if (removable.isEmpty() && kept.isEmpty() && !created.isEmpty()) {
         kept.put(created.getFirst(), "No longer exists");
      }
   }

   List<Path> removable() {
      return List.copyOf(removable);
   }

   /// With the reason for each.
   Map<Path, String> kept() {
      return kept;
   }

   /// Adds to `into` what may go of `path`. Returns whether that is all of it.
   private boolean sort(Path path, List<Path> into) {
      try {
         if (folders.contains(path) && Deletion.isRealFolder(path)) {
            return sortFolder(path, into);
         }
         Optional<String> objection = objection(path);
         objection.ifPresentOrElse(reason -> kept.put(path, reason), () -> into.add(path));
         return objection.isEmpty();
      } catch (IOException e) {
         kept.put(path, "Could not be read, so it was kept");
         return false;
      }
   }

   private boolean sortFolder(Path folder, List<Path> into) throws IOException {
      List<Path> inside = new ArrayList<>();
      boolean whole = true;
      for (Path child : Deletion.children(folder)) {
         whole &= sort(child, inside);
      }
      into.addAll(whole ? List.of(folder) : inside);
      return whole;
   }

   private Optional<String> objection(Path path) throws IOException {
      Copied copy = copies.get(path);
      if (copy == null) {
         return Optional.of("Added after copying, so it was kept");
      }
      if (copy.replaced()) {
         return Optional.of("Kept, because the file it replaced cannot be brought back");
      }
      BasicFileAttributes now = Transfer.read(path);
      if (now.isDirectory() || now.size() != copy.size() || !now.lastModifiedTime().equals(copy.modified())) {
         return Optional.of("Changed after copying, so it was kept");
      }
      return Files.exists(copy.from(), LinkOption.NOFOLLOW_LINKS) ? Optional.empty()
            : Optional.of("Kept, because the original is gone");
   }
}
