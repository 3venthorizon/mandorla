package com.devlambda.mandorla.core.settings;

import com.devlambda.mandorla.core.panel.Grouping;
import com.devlambda.mandorla.core.panel.Side;
import com.devlambda.mandorla.core.panel.Sort;
import com.devlambda.mandorla.core.server.Protocol;
import com.devlambda.mandorla.core.server.Server;
import com.google.common.jimfs.Configuration;
import com.google.common.jimfs.Jimfs;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.FileSystem;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PropertiesStoreTest {

   private final FileSystem fs = Jimfs.newFileSystem(Configuration.windows());
   private final Path file = fs.getPath("C:\\new folder\\settings.properties");
   private final PropertiesStore store = new PropertiesStore(file);

   @Test
   void loadsWhatItSaved() throws IOException {
      Settings.Panel left = new Settings.Panel(Optional.of(fs.getPath("C:\\Müsik\\日本 #1 = x")),
            new Sort(Sort.Key.SIZE, false), true, 300.5, Grouping.MODIFIED);
      Settings settings = new Settings(left, Settings.Panel.DEFAULT, Side.RIGHT,
            Optional.of(new Settings.Window(-1200, 40, 1000, 700, true)), List.of("file.copy", "panel.up"),
            List.of(fs.getPath("D:\\a,b=c"), fs.getPath("D:\\")), List.of(fs.getPath("C:\\x")),
            Optional.of(fs.getPath("C:\\My Tools\\edit.exe")), Settings.Theme.DARK,
            List.of(new Server("amy", "web01", 22), new Server("a@b", "fe80::1", 2222),
                  new Server(Protocol.FTP, "amy", "nas", 21)),
            Map.of(new Server("a@b", "fe80::1", 2222), fs.getPath("C:\\keys\\deploy")), false,
            List.of("type", "size"));
      store.save(Settings.DEFAULT);
      store.save(settings);
      assertEquals(settings, store.load());
   }

   @Test
   void damagedValuesFallBackOneByOne() throws IOException {
      assertEquals(Settings.DEFAULT, store.load());
      Files.createDirectories(file.getParent());
      Files.writeString(file, "active=MIDDLE\ntheme=PINK\nleft.sort=SIZE\nleft.treeWidth=NaN\nright.treeWidth=-5\n"
            + "left.folder=C:\\\\a\nleft.grouping=STACKED\nright.folder=?*<\n"
            + "window.x=1\nwindow.y=oops\nwindow.width=5\nwindow.height=5\n"
            + "favourite.0=?*<\nfavourite.1=C:\\\\ok\n"
            + "server.0=nonsense\nserver.0.keyFile=C:\\\\a\nserver.1.keyFile=?*<\nserver.1=amy@NAS\n");
      Settings.Panel left = new Settings.Panel(Optional.of(fs.getPath("C:\\a")), new Sort(Sort.Key.SIZE, true), false,
            Settings.DEFAULT_TREE_WIDTH, Grouping.NONE);
      assertEquals(new Settings(left, Settings.Panel.DEFAULT, Side.LEFT, Optional.empty(), List.of(),
            List.of(fs.getPath("C:\\ok")), List.of(), Optional.empty(),
            Settings.Theme.SYSTEM, List.of(new Server("amy", "nas", 22)), Map.of(), true, List.of()), store.load());
      Files.writeString(file, "broken=\\uZZZZ");
      assertEquals(Settings.DEFAULT, store.load());
   }
}
