package com.devlambda.mandorla.archive;

import com.devlambda.mandorla.core.fs.AttributeEditor;
import com.devlambda.mandorla.core.fs.FileEntry;
import com.devlambda.mandorla.core.fs.FileSource;
import com.devlambda.mandorla.core.fs.SourcedFileSystem;
import com.devlambda.mandorla.core.operation.Job;
import com.devlambda.mandorla.core.operation.OperationService;
import com.devlambda.mandorla.core.operation.Prompts;
import com.devlambda.mandorla.core.operation.Trash;
import com.devlambda.mandorla.core.panel.Side;
import com.google.common.jimfs.Configuration;
import com.google.common.jimfs.Jimfs;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.ReadOnlyFileSystemException;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Executor;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ArchivesTest {

   private static final Executor DIRECT = Runnable::run;

   @TempDir
   private Path folder;
   private final CompressArchives archives = new CompressArchives();

   @AfterEach
   void close() {
      archives.close();
   }

   @ParameterizedTest
   @ValueSource(strings = {"a.zip", "a.7z", "a.tar", "a.tar.gz", "a.tar.bz2", "a.tar.xz"})
   void eachKindListsItsFoldersAndReadsItsFiles(String name) throws IOException {
      Path file = Fixtures.write(folder.resolve(name), Fixtures.entries("docs/notes.txt", "hello",
            "photos/kyoto/temple.jpg", "jpg", "empty/", null));
      assertTrue(archives.opens(file));
      Path root = archives.open(file);
      assertEquals(List.of("docs", "empty", "photos"), names(root));
      assertEquals("hello", Files.readString(root.resolve("docs/notes.txt")));
      assertTrue(Files.isDirectory(root.resolve("photos/kyoto")));
      assertEquals(3, Files.size(root.resolve("photos/kyoto/temple.jpg")));
      assertEquals(FileTime.from(Fixtures.TIME), Files.getLastModifiedTime(root.resolve("docs/notes.txt")));
      assertEquals(List.of("temple.jpg"), names(root.resolve("photos/kyoto")));
   }

   @Test
   void theSourceListsWhatIsInsideAndNamesTheArchive() throws IOException {
      Path file = Fixtures.write(folder.resolve("a.zip"), Fixtures.entries("docs/notes.txt", "hello", ".hid", ""));
      Path root = archives.open(file);
      FileSource source = ((SourcedFileSystem) root.getFileSystem()).source();
      List<FileEntry> entries = source.list(root);
      assertEquals(List.of("docs", ".hid"),
            entries.stream()
                  .map(FileEntry::name)
                  .toList());
      assertTrue(entries.getFirst().directory());
      assertTrue(entries.getLast().hidden());
      assertEquals(Optional.of(file), source.container(root.resolve("docs")));
      assertTrue(source.readOnly(root));
      assertEquals("a.zip", source.rootName(root));
      assertEquals(List.of(), source.roots());
   }

   @Test
   void anInsidePathReadsAsTheArchiveFollowedByTheNames() throws IOException {
      Path file = Fixtures.write(folder.resolve("a.zip"), Fixtures.entries("docs/notes.txt", "hello"));
      Path root = archives.open(file);
      String separator = file.getFileSystem().getSeparator();
      assertEquals(file.toString(), root.toString());
      assertEquals(file + separator + "docs" + separator + "notes.txt", root.resolve("docs/notes.txt").toString());
      assertEquals("docs/notes.txt", root.relativize(root.resolve("docs/notes.txt")).toString());
      assertEquals(root, root.resolve("docs/notes.txt").getParent().getParent());
   }

   @Test
   void namesThatClimbOutAreDropped() throws IOException {
      Path file = Fixtures.write(folder.resolve("a.zip"), Fixtures.entries("../evil.txt", "x", "a/../../b.txt", "x",
            "/abs.txt", "x", "win\\dows.txt", "x"));
      Path root = archives.open(file);
      assertEquals(List.of("abs.txt", "win"), names(root));
      assertEquals(List.of("dows.txt"), names(root.resolve("win")));
   }

   @Test
   void nothingInAnArchiveChanges() throws IOException {
      Path file = Fixtures.write(folder.resolve("a.zip"), Fixtures.entries("notes.txt", "hello"));
      Path root = archives.open(file);
      Path notes = root.resolve("notes.txt");
      assertTrue(root.getFileSystem().isReadOnly());
      assertThrows(ReadOnlyFileSystemException.class, () -> Files.writeString(notes, "changed"));
      assertThrows(ReadOnlyFileSystemException.class, () -> Files.delete(notes));
      assertThrows(ReadOnlyFileSystemException.class, () -> Files.createDirectory(root.resolve("new")));
      assertThrows(ReadOnlyFileSystemException.class, () -> Files.move(notes, root.resolve("moved.txt")));
      assertThrows(ReadOnlyFileSystemException.class, () -> Files.setLastModifiedTime(notes, FileTime.fromMillis(0)));
      assertFalse(Files.isWritable(notes));
      assertEquals("hello", Files.readString(notes));
   }

   @Test
   void copyingOutTakesTheTreeWithItsTimes() throws IOException {
      Path file = Fixtures.write(folder.resolve("a.tar.gz"), Fixtures.entries("docs/one.txt", "1",
            "docs/sub/two.txt", "22"));
      Path root = archives.open(file);
      Path out = Files.createDirectory(folder.resolve("out"));
      List<Job> done = new ArrayList<>();
      OperationService service = new OperationService(DIRECT, DIRECT, nothing(Trash.class),
            nothing(AttributeEditor.class), nothing(Prompts.class));
      service.onFinished(done::add);
      service.start(Job.copy(Side.LEFT, List.of(root.resolve("docs")), out));
      assertTrue(done.getFirst().succeeded(), done.getFirst().failures().toString());
      assertEquals("1", Files.readString(out.resolve("docs/one.txt")));
      assertEquals("22", Files.readString(out.resolve("docs/sub/two.txt")));
      assertEquals(FileTime.from(Fixtures.TIME), Files.getLastModifiedTime(out.resolve("docs/sub/two.txt")));
   }

   @Test
   void linksInATarArePointedThrough() throws IOException {
      Path file = Fixtures.write(folder.resolve("a.tar"), Fixtures.entries("docs/notes.txt", "hello",
            "latest", "->docs", "copy.txt", "=>docs/notes.txt", "nowhere", "->../../etc"));
      Path root = archives.open(file);
      assertTrue(Files.isSymbolicLink(root.resolve("latest")));
      assertTrue(Files.isDirectory(root.resolve("latest")));
      assertEquals("hello", Files.readString(root.resolve("latest/notes.txt")));
      assertEquals(root.getFileSystem().getPath("docs"), Files.readSymbolicLink(root.resolve("latest")));
      assertEquals("hello", Files.readString(root.resolve("copy.txt")));
      assertFalse(Files.exists(root.resolve("nowhere")));
   }

   @Test
   void anArchiveThatChangedIsReadAgain() throws IOException {
      Path file = Fixtures.write(folder.resolve("a.zip"), Fixtures.entries("one.txt", "1"));
      Path root = archives.open(file);
      assertEquals("1", Files.readString(root.resolve("one.txt")));
      Fixtures.write(file, Fixtures.entries("one.txt", "11", "two.txt", "2"));
      assertEquals(List.of("one.txt", "two.txt"), names(root));
      assertEquals("11", Files.readString(root.resolve("one.txt")));
      assertEquals(root, archives.open(file));
   }

   @Test
   void anArchiveInAnArchiveOpensFromACopy() throws IOException {
      Path inner = Fixtures.write(folder.resolve("inner.zip"), Fixtures.entries("x.txt", "deep"));
      Path outer = folder.resolve("outer.tar");
      Fixtures.write(outer, Fixtures.entries("inner.zip", Files.readAllBytes(inner)));
      Path innerRoot = archives.open(archives.open(outer).resolve("inner.zip"));
      String separator = outer.getFileSystem().getSeparator();
      assertEquals(outer + separator + "inner.zip" + separator + "x.txt", innerRoot.resolve("x.txt").toString());
   }

   @Test
   void anArchiveOnAnotherFileSystemOpensFromACopy() throws IOException {
      FileSystem other = Jimfs.newFileSystem(Configuration.unix());
      Path local = Fixtures.write(folder.resolve("a.7z"), Fixtures.entries("x.txt", "far"));
      Path file = Files.copy(local, other.getPath("/a.7z"));
      assertEquals("far", Files.readString(archives.open(file).resolve("x.txt")));
      assertEquals("/a.7z/x.txt", archives.open(file).resolve("x.txt").toString());
   }

   @Test
   void aFileWithAnotherNameIsKnownByItsBytes() throws IOException {
      Path file = Fixtures.write(folder.resolve("book.zip"), Fixtures.entries("mimetype", "application/epub+zip"));
      Path book = Files.move(file, folder.resolve("book.epub"));
      assertFalse(archives.opens(book));
      assertEquals(List.of("mimetype"), names(archives.open(book)));
      Path text = Files.writeString(folder.resolve("plain.txt"), "Not an archive");
      assertThrows(IOException.class, () -> archives.open(text));
   }

   @Test
   void aFileIsTakenOutToBeOpenedByItsProgram() throws IOException {
      Path file = Fixtures.write(folder.resolve("a.zip"), Fixtures.entries("docs/notes.txt", "hello"));
      Path copy = archives.extract(archives.open(file).resolve("docs/notes.txt"));
      assertEquals(FileSystems.getDefault(), copy.getFileSystem());
      assertEquals("notes.txt", copy.getFileName().toString());
      assertEquals("hello", Files.readString(copy));
      archives.close();
      assertFalse(Files.exists(copy));
   }

   private static List<String> names(Path directory) throws IOException {
      try (Stream<Path> paths = Files.list(directory)) {
         return paths
               .map(p -> p.getFileName().toString())
               .sorted()
               .toList();
      }
   }

   /// Answers every call with nothing.
   private static <T> T nothing(Class<T> type) {
      return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type},
            (proxy, method, arguments) -> empty(method.getReturnType())));
   }

   private static Object empty(Class<?> type) {
      if (type == Optional.class) return Optional.empty();
      if (type == boolean.class) return false;
      return type == int.class ? 0 : null;
   }
}
