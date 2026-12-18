package com.devlambda.mandorla.core.tools;

import com.devlambda.mandorla.core.command.Command;
import com.devlambda.mandorla.core.command.CommandRegistry;
import com.devlambda.mandorla.core.command.DefaultCommands;
import com.devlambda.mandorla.core.command.KeyChord;
import com.devlambda.mandorla.core.fs.FileOpener;
import com.devlambda.mandorla.core.fs.NioFileSource;
import com.devlambda.mandorla.core.panel.PanelModel;
import com.devlambda.mandorla.core.panel.Side;
import com.devlambda.mandorla.core.panel.Workspace;
import com.google.common.jimfs.Configuration;
import com.google.common.jimfs.Jimfs;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.FileSystem;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PathCommandsTest {

   private static final Executor DIRECT = Runnable::run;
   private static final String NL = System.lineSeparator();

   private final FileSystem fs = Jimfs.newFileSystem(Configuration.unix());
   private final List<String> copied = new ArrayList<>();
   private Workspace workspace;
   private CommandRegistry registry;
   private Command copyPath;
   private Command copyFolderPath;

   @BeforeEach
   void setUp() throws IOException {
      Files.createDirectories(fs.getPath("/p/folder"));
      Files.createFile(fs.getPath("/p/a"));
      Files.createFile(fs.getPath("/p/b"));
      NioFileSource source = new NioFileSource(fs);
      workspace = new Workspace(new PanelModel(source, DIRECT, DIRECT), new PanelModel(source, DIRECT, DIRECT));
      FileOpener ignore = f -> { };
      registry = DefaultCommands.create(ignore);
      PathCommands.install(registry, (side, text) -> copied.add(side + " " + text));
      copyPath = registry.find(DefaultCommands.COPY_PATH).orElseThrow();
      copyFolderPath = registry.find(DefaultCommands.COPY_FOLDER_PATH).orElseThrow();
   }

   @Test
   void copiesTheMarkedPathsOrElseTheOneAtTheCursor() {
      assertFalse(copyPath.isEnabled(workspace));
      PanelModel panel = workspace.active();
      panel.navigate(fs.getPath("/p"));
      assertTrue(registry.forKey(KeyChord.parse("Mod+Shift+C")).filter(c -> c.run(workspace)).isPresent());
      assertEquals(List.of("LEFT /p/folder"), copied);

      panel.toggleMark(1);
      panel.toggleMark(2);
      copyPath.run(workspace);
      assertEquals("LEFT /p/a" + NL + "/p/b", copied.getLast());
   }

   @Test
   void copiesTheFolderOfTheActivePanel() {
      assertFalse(copyFolderPath.isEnabled(workspace));
      workspace.panel(Side.RIGHT).navigate(fs.getPath("/p/folder"));
      workspace.activate(Side.RIGHT);
      copyFolderPath.run(workspace);
      assertEquals(List.of("RIGHT /p/folder"), copied);
   }
}
