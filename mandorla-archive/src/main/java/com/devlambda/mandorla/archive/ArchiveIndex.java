package com.devlambda.mandorla.archive;

import com.devlambda.mandorla.archive.Reader.Item;
import com.devlambda.mandorla.archive.Reader.Kind;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/// The tree of an archive's entries, read once. Folders the archive leaves out, as zips often do, are added.
/// Names with `..` are dropped and a leading `/` is ignored, so that nothing lies outside the root (zip slip).
final class ArchiveIndex {

   /// Links of links are followed this far, as Linux does.
   private static final int MOST_LINKS = 40;

   private final Node root = new Node("", null, true, 0, Instant.EPOCH, -1, null);

   /// `backslashes`: whether `\` separates names too, as some tools on Windows write them.
   ArchiveIndex(List<Item> items, boolean backslashes) {
      List<Node> hardLinks = new ArrayList<>();
      for (Item item : items) {
         List<String> names = names(backslashes ? item.name().replace('\\', '/') : item.name());
         if (names == null || names.isEmpty()) continue;
         Node node = add(names, item);
         if (node != null && item.kind() == Kind.HARD_LINK) hardLinks.add(node);
      }
      hardLinks.forEach(this::takeContent);
   }

   Node root() {
      return root;
   }

   /// The node at the names, or null. Links on the way are followed; the last is followed only if `follow`.
   Node find(List<String> names, boolean follow) {
      return walk(names, follow, MOST_LINKS);
   }

   /// Null for `..` anywhere: an inner path is already normal.
   static List<String> names(String path) {
      List<String> names = new ArrayList<>();
      for (String name : path.split("/")) {
         if ("..".equals(name)) return null;
         if (!name.isEmpty() && !".".equals(name)) names.add(name);
      }
      return names;
   }

   private Node walk(List<String> names, boolean follow, int links) {
      Node node = root;
      for (int i = 0; i < names.size() && node != null; i++) {
         Node next = node.children.get(names.get(i));
         boolean last = i == names.size() - 1;
         if (next != null && next.target != null && (follow || !last)) {
            if (links == 0) return null;
            next = target(next, links - 1);
         }
         node = next;
      }
      return node;
   }

   /// A link can point anywhere in the archive, relative to its folder or from its root.
   private Node target(Node link, int links) {
      boolean absolute = link.target.startsWith("/");
      List<String> names = new ArrayList<>(absolute ? List.of() : link.parent.path());
      for (String name : link.target.split("/")) {
         if ("..".equals(name)) {
            if (names.isEmpty()) return null;
            names.removeLast();
         } else if (!name.isEmpty() && !".".equals(name)) {
            names.add(name);
         }
      }
      return walk(names, true, links);
   }

   private Node add(List<String> names, Item item) {
      Node parent = root;
      for (String name : names.subList(0, names.size() - 1)) {
         Node child = parent.children.get(name);
         if (child == null || !child.directory) {
            child = new Node(name, parent, true, 0, item.modified(), -1, null);
            parent.children.put(name, child);
         }
         parent = child;
      }
      String name = names.getLast();
      Node existing = parent.children.get(name);
      boolean folder = item.kind() == Kind.FOLDER;
      // A file never takes the place of a folder that holds something.
      if (existing != null && existing.directory && !existing.children.isEmpty() && !folder) return null;
      Node node = new Node(name, parent, folder, folder ? 0 : item.size(), item.modified(),
            folder ? -1 : item.ordinal(), item.kind() == Kind.LINK ? item.target() : null);
      if (existing != null && existing.directory && folder) node.children.putAll(existing.children);
      node.children.values().forEach(child -> child.parent = node);
      parent.children.put(name, node);
      return item.kind() == Kind.HARD_LINK ? node.hardLink(item.target()) : node;
   }

   /// Tar keeps the content of a hard link once, in the entry it names.
   private void takeContent(Node link) {
      List<String> names = names(link.hardTarget);
      Node source = names == null ? null : find(names, true);
      if (source == null || source.directory || source == link) {
         link.parent.children.remove(link.name);
      } else {
         link.ordinal = source.ordinal;
         link.size = source.size;
      }
   }

   static final class Node {

      final String name;
      final boolean directory;
      final Instant modified;
      /// Where a symbolic link points; null for others.
      final String target;
      final Map<String, Node> children = new LinkedHashMap<>();
      Node parent;
      long size;
      /// The place of the content in the archive; -1 for folders.
      int ordinal;
      private String hardTarget;

      private Node(String name, Node parent, boolean directory, long size, Instant modified, int ordinal,
            String target) {
         this.name = name;
         this.parent = parent;
         this.directory = directory;
         this.size = size;
         this.modified = modified;
         this.ordinal = ordinal;
         this.target = target;
      }

      Collection<Node> children() {
         return children.values();
      }

      /// From the root, without it.
      List<String> path() {
         List<String> names = new ArrayList<>();
         for (Node node = this; node.parent != null; node = node.parent) {
            names.addFirst(node.name);
         }
         return names;
      }

      private Node hardLink(String target) {
         hardTarget = target;
         return this;
      }
   }
}
