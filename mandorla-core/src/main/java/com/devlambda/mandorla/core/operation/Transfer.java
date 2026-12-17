package com.devlambda.mandorla.core.operation;

import com.devlambda.mandorla.core.fs.FileEntry;
import com.devlambda.mandorla.core.operation.Decision.Choice;
import com.devlambda.mandorla.core.operation.Step.Copied;
import com.devlambda.mandorla.core.operation.Step.Created;
import com.devlambda.mandorla.core.operation.Step.Emptying;
import com.devlambda.mandorla.core.operation.Step.Moved;
import com.devlambda.mandorla.core.operation.Step.Removed;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.CopyOption;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.DosFileAttributeView;
import java.nio.file.attribute.DosFileAttributes;
import java.nio.file.attribute.PosixFileAttributeView;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Function;

/// Copies or moves the sources of one job into its target folder.
///
/// - A file is written under a temporary name and renamed when complete, so a cancelled copy leaves nothing behind.
/// - A moved original is removed only once everything below it has arrived.
/// - Links are copied as links and never followed.
/// - A file that fails is reported and the rest continues.
final class Transfer {

   private static final int BUFFER_SIZE = 256 * 1024;

   private final Job job;
   private final boolean moving;
   private final Function<Conflict, Decision> resolver;
   private Choice remembered;

   Transfer(Job job, Function<Conflict, Decision> resolver) {
      this.job = job;
      this.moving = job.kind() != Job.Kind.COPY;
      this.resolver = resolver;
   }

   void run() {
      List<Path> remaining = new ArrayList<>();
      for (Path source : job.sources()) {
         job.checkCancelled();
         if (!moving || !renamed(source)) remaining.add(source);
      }
      remaining.forEach(s -> job.addTotal(sizeOf(s)));
      remaining.forEach(this::transferTop);
   }

   /// Moves one entry to exactly `target`, which must be free.
   void moveExactly(Path source, Path target) throws IOException {
      BasicFileAttributes attributes = read(source);
      requireFree(source, target);
      if (!rename(source, target)) place(source, attributes, new Slot(target, false));
   }

   /// Moving within a volume is a rename: instant, and no need to measure the source first.
   private boolean renamed(Path source) {
      try {
         Path target = within(job.target(), source);
         if (exists(target) || !rename(source, target)) return false;
         job.steps().add(new Moved(source, target, 0, false));
         return true;
      } catch (IOException | InvalidPathException e) {
         // The regular route meets the same problem and reports it.
         return false;
      }
   }

   private void transferTop(Path source) {
      try {
         if (Files.isDirectory(source, LinkOption.NOFOLLOW_LINKS)
               && isInside(job.target().toRealPath(), source)) {
            throw new IOException("A folder cannot be placed inside itself");
         }
      } catch (IOException e) {
         job.fail(source, e);
         return;
      }
      transfer(source, job.target());
   }

   /// Asks for each folder on the way up, because the same one can have several paths: by another drive letter, or by
   /// signing in to a server twice.
   private static boolean isInside(Path folder, Path other) throws IOException {
      for (Path p = folder; p != null; p = p.getParent()) {
         if (Files.isSameFile(p, other)) return true;
      }
      return false;
   }

   /// Where the source goes in this folder. A name may mean something else on the other side: `..\x` is an ordinary
   /// one on Linux, but would leave the folder on Windows.
   private static Path within(Path directory, Path source) throws IOException {
      String name = source.getFileName().toString();
      if (Names.isDirect(directory, name)) return directory.resolve(name);
      throw new IOException("This name is not allowed there");
   }

   /// Returns whether everything arrived, so that the caller may remove the original folder.
   private boolean transfer(Path source, Path directory) {
      job.checkCancelled();
      try {
         BasicFileAttributes attributes = read(source);
         Slot slot = settle(source, attributes, within(directory, source));
         if (slot == null) {
            job.advance(sizeOf(source));
            return false;
         }
         return place(source, attributes, slot);
      } catch (IOException | InvalidPathException e) {
         job.checkCancelled();
         job.fail(source, e);
         return false;
      }
   }

   /// Where the source may go, or null to skip it.
   private Slot settle(Path source, BasicFileAttributes attributes, Path target) throws IOException {
      if (!exists(target)) return new Slot(target, false);
      if (Files.isSameFile(source, target)) {
         if (moving) throw new IOException("Already in this folder");
         return new Slot(Names.unused(target), false);
      }
      BasicFileAttributes existing = read(target);
      if (attributes.isDirectory() && existing.isDirectory()) return new Slot(target, true);
      boolean replaceable = !attributes.isDirectory() && !existing.isDirectory();
      return switch (decide(new Conflict(entry(source, attributes), entry(target, existing), replaceable))) {
         case REPLACE -> new Slot(target, true);
         case KEEP_BOTH -> new Slot(Names.unused(target), false);
         case SKIP -> null;
         case CANCEL -> throw new CancellationException();
      };
   }

   private Choice decide(Conflict conflict) {
      if (remembered != null && (remembered != Choice.REPLACE || conflict.replaceable())) return remembered;
      Decision decision = resolver.apply(conflict);
      if (decision.choice() == Choice.REPLACE && !conflict.replaceable()) {
         throw new IllegalStateException("Not replaceable: " + conflict.existing().path());
      }
      if (decision.forAll()) remembered = decision.choice();
      return decision.choice();
   }

   private boolean place(Path source, BasicFileAttributes attributes, Slot slot) throws IOException {
      boolean merging = attributes.isDirectory() && slot.occupied();
      if (moving && !merging) {
         long size = sizeOf(source);
         if (rename(source, slot.path())) {
            job.advance(size);
            job.steps().add(new Moved(source, slot.path(), 0, slot.occupied()));
            return true;
         }
      }
      if (attributes.isDirectory()) return placeFolder(source, attributes, slot);
      if (attributes.isSymbolicLink()) {
         copyLink(source, slot);
      } else {
         copyFile(source, attributes, slot);
      }
      if (moving) {
         Deletion.remove(source);
         job.steps().add(new Moved(source, slot.path(), attributes.size(), slot.occupied()));
      } else {
         BasicFileAttributes copy = read(slot.path());
         job.steps().add(new Copied(source, slot.path(), copy.size(), copy.lastModifiedTime(), slot.occupied()));
      }
      return true;
   }

   private boolean placeFolder(Path source, BasicFileAttributes attributes, Slot slot) throws IOException {
      if (attributes.isOther()) {
         // A Windows junction: following it could copy far more than the user sees, or never end.
         throw new IOException("Linked folders are not copied");
      }
      List<Path> children = Deletion.children(source);
      if (!slot.occupied()) {
         Files.createDirectory(slot.path());
         job.steps().add(new Created(slot.path()));
      }
      if (moving) job.steps().add(new Emptying(source, slot.occupied() ? source : slot.path(), attributes));
      boolean complete = true;
      for (Path child : children) {
         complete &= transfer(child, slot.path());
      }
      if (!slot.occupied()) copyAttributes(source, attributes, slot.path());
      if (moving && complete) {
         Deletion.remove(source);
         job.steps().add(new Removed(source));
      }
      return complete;
   }

   /// What the link points to is kept as it is, even if there is no such thing on the other side.
   private static void copyLink(Path source, Slot slot) throws IOException {
      Path target = slot.path();
      if (source.getFileSystem() == target.getFileSystem()) {
         Files.copy(source, target, slot.options(LinkOption.NOFOLLOW_LINKS));
         return;
      }
      String goal = Files.readSymbolicLink(source).toString()
            .replace(source.getFileSystem().getSeparator(), target.getFileSystem().getSeparator());
      // Made beside it first, as this computer may not allow links, and the replaced file would be gone.
      Path part = partOf(target);
      try {
         Files.createSymbolicLink(part, target.getFileSystem().getPath(goal));
         Files.move(part, target, slot.options());
      } finally {
         Files.deleteIfExists(part);
      }
   }

   private static Path partOf(Path target) {
      return target.resolveSibling(".mandorla-" + Long.toHexString(System.nanoTime()) + ".part");
   }

   private void copyFile(Path source, BasicFileAttributes attributes, Slot slot) throws IOException {
      Path part = partOf(slot.path());
      try {
         copyBytes(source, part);
         copyAttributes(source, attributes, part);
         Files.move(part, slot.path(), slot.options());
      } finally {
         Files.deleteIfExists(part);
      }
   }

   private void copyBytes(Path source, Path part) throws IOException {
      byte[] buffer = new byte[BUFFER_SIZE];
      try (InputStream in = Files.newInputStream(source);
            OutputStream out = Files.newOutputStream(part, StandardOpenOption.CREATE_NEW)) {
         for (int n = in.read(buffer); n >= 0; n = in.read(buffer)) {
            job.checkCancelled();
            out.write(buffer, 0, n);
            job.advance(n);
         }
      }
   }

   /// The same file in another case counts as free, as renaming only changes its case.
   static void requireFree(Path source, Path target) throws IOException {
      if (exists(target) && !Files.isSameFile(source, target)) throw new FileAlreadyExistsException(target.toString());
   }

   /// `ATOMIC_MOVE` because a plain move ignores a change of letter case on Windows. It also replaces silently.
   /// False when the target is on another volume and the contents have to be copied.
   static boolean rename(Path source, Path target) throws IOException {
      try {
         Files.move(source, target, StandardCopyOption.ATOMIC_MOVE);
         return true;
      } catch (AtomicMoveNotSupportedException e) {
         return false;
      }
   }

   /// Best effort: contents that arrived intact are not a failure because the target cannot store an attribute.
   static void copyAttributes(Path source, BasicFileAttributes attributes, Path target) {
      try {
         Files.setLastModifiedTime(target, attributes.lastModifiedTime());
         DosFileAttributeView fromDos = Files.getFileAttributeView(source, DosFileAttributeView.class);
         DosFileAttributeView toDos = Files.getFileAttributeView(target, DosFileAttributeView.class);
         if (fromDos != null && toDos != null) {
            DosFileAttributes dos = fromDos.readAttributes();
            toDos.setHidden(dos.isHidden());
            toDos.setSystem(dos.isSystem());
            toDos.setReadOnly(dos.isReadOnly());
         }
         PosixFileAttributeView fromPosix = Files.getFileAttributeView(source, PosixFileAttributeView.class);
         PosixFileAttributeView toPosix = Files.getFileAttributeView(target, PosixFileAttributeView.class);
         if (fromPosix != null && toPosix != null) toPosix.setPermissions(fromPosix.readAttributes().permissions());
      } catch (IOException | UnsupportedOperationException e) {
         return;
      }
   }

   /// `Files.exists` also says no when it could not find out, and the file would then be replaced.
   private static boolean exists(Path path) throws IOException {
      try {
         read(path);
         return true;
      } catch (NoSuchFileException e) {
         return false;
      }
   }

   static BasicFileAttributes read(Path path) throws IOException {
      return Files.readAttributes(path, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
   }

   private static FileEntry entry(Path path, BasicFileAttributes attributes) {
      return new FileEntry(path, path.getFileName().toString(), attributes.isDirectory(),
            attributes.isSymbolicLink(), attributes.size(), attributes.lastModifiedTime().toInstant(), false);
   }

   private static long sizeOf(Path path) {
      AtomicLong size = new AtomicLong();
      try {
         Files.walkFileTree(path, new SizeVisitor(size));
      } catch (IOException e) {
         return size.get();
      }
      return size.get();
   }

   private record Slot(Path path, boolean occupied) {

      CopyOption[] options(CopyOption... extra) {
         List<CopyOption> options = new ArrayList<>(List.of(extra));
         if (occupied) options.add(StandardCopyOption.REPLACE_EXISTING);
         return options.toArray(CopyOption[]::new);
      }
   }

   private static final class SizeVisitor extends SimpleFileVisitor<Path> {

      private final AtomicLong size;

      SizeVisitor(AtomicLong size) {
         this.size = size;
      }

      @Override
      public FileVisitResult preVisitDirectory(Path directory, BasicFileAttributes attributes) {
         return attributes.isOther() ? FileVisitResult.SKIP_SUBTREE : FileVisitResult.CONTINUE;
      }

      @Override
      public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) {
         size.addAndGet(attributes.size());
         return FileVisitResult.CONTINUE;
      }

      @Override
      public FileVisitResult visitFileFailed(Path file, IOException e) {
         return FileVisitResult.CONTINUE;
      }

      @Override
      public FileVisitResult postVisitDirectory(Path directory, IOException e) {
         return FileVisitResult.CONTINUE;
      }
   }
}
