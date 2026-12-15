package com.devlambda.mandorla.core.preview;

import com.devlambda.mandorla.core.fs.FileEntry;
import com.devlambda.mandorla.core.fs.NioFileSource;
import com.google.common.jimfs.Configuration;
import com.google.common.jimfs.Jimfs;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystem;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HexFormat;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

class FilePreviewerTest {

   private final FileSystem fs = Jimfs.newFileSystem(Configuration.unix());
   private final NioFileSource source = new NioFileSource(fs);
   private final FilePreviewer previewer = new FilePreviewer(source);

   @Test
   void readsTextInTheUsualEncodings() throws IOException {
      Preview expected = new Preview.Text(List.of("Grüße", "ok"), true);
      String text = "Grüße\r\nok\n";
      assertEquals(expected, preview(text.getBytes(StandardCharsets.UTF_8)));
      assertEquals(expected, preview(("﻿" + text).getBytes(StandardCharsets.UTF_8)));
      assertEquals(expected, preview(("﻿" + text).getBytes(StandardCharsets.UTF_16LE)));
      assertEquals(expected, preview(text.getBytes(Charset.forName("windows-1252"))));
   }

   @Test
   void readsOnlyTheStartOfALongText() throws IOException {
      // The two-byte characters start at odd offsets, so the limit cuts one in half.
      Preview.Text text = assertInstanceOf(Preview.Text.class,
            preview(("x" + "é".repeat(600_000)).getBytes(StandardCharsets.UTF_8)));
      assertFalse(text.complete());
      assertEquals("xééé", text.lines().getFirst().substring(0, 4));
      assertEquals(2001, text.lines().getFirst().length());
   }

   @Test
   void saysWhyThereIsNothingToShow() throws IOException {
      assertEquals(new Preview.None("Empty file"), preview(new byte[0]));
      assertEquals(new Preview.None("No preview"), preview(new byte[]{'M', 'Z', 0, 1, 2}));
      assertEquals(new Preview.None("No preview"), preview(new byte[]{'a', 1, 2, 3, 4}));
      Files.createDirectories(fs.getPath("/d/sub/one"));
      assertEquals(new Preview.Folder(1), previewer.preview(source.list(fs.getPath("/d")).getFirst()));
   }

   @Test
   void turnsPhotosUpright() throws IOException {
      assertEquals(90, rotation("FFD8 FFE0 0004 0000 FFE1 0022 457869660000 4D4D002A00000008"
            + "0001 0112 0003 00000001 00060000 FFDA"));
      assertEquals(270, rotation("FFD8 FFE1 0022 457869660000 49492A0008000000 0100 1201 0300 01000000 08000000"));
      assertEquals(0, rotation("FFD8 FFE1 0022 457869660000 4D4D002A7FFFFFFF"), "damaged");
      assertEquals(0, rotation("89504E47 0D0A1A0A"), "not a JPEG");
   }

   private int rotation(String hex) throws IOException {
      return assertInstanceOf(Preview.Picture.class, preview(HexFormat.of().parseHex(hex.replace(" ", ""))))
            .rotation();
   }

   private Preview preview(byte[] content) throws IOException {
      Path folder = Files.createDirectories(fs.getPath("/f"));
      Files.write(folder.resolve("file"), content);
      FileEntry entry = source.list(folder).getFirst();
      return previewer.preview(entry);
   }
}
