package com.devlambda.mandorla.app;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DefaultFileManagerTest {

   private static final String US = DefaultFileManager.DESKTOP_FILE;
   private static final String GIO = """
         Default application for “inode/directory”: org.gnome.Nautilus.desktop
         Registered applications:
         \torg.gnome.Nautilus.desktop
         \t%s
         Recommended applications:
         \torg.gnome.Nautilus.desktop
         """.formatted(US);

   @Test
   void readsWhatGioSays() {
      assertEquals(Optional.of("org.gnome.Nautilus.desktop"), DefaultFileManager.defaultIn(GIO));
      assertEquals(List.of("org.gnome.Nautilus.desktop", US), DefaultFileManager.registeredIn(GIO));
      assertEquals(Optional.empty(), DefaultFileManager.defaultIn("No default applications for “inode/directory”\n"));
   }

   @Test
   void forgetsOnlyThisAppAsDefaultForFolders() {
      String list = """
            [Added Associations]
            inode/directory=%s;
            [Default Applications]
            text/plain=gedit.desktop;
            inode/directory=%s;nemo.desktop;
            """.formatted(US, US);
      assertEquals("""
            [Added Associations]
            inode/directory=%s;
            [Default Applications]
            text/plain=gedit.desktop;
            inode/directory=nemo.desktop;
            """.formatted(US), DefaultFileManager.without(list, US));
   }

   @Test
   void dropsTheLineWhenNothingIsLeft() {
      assertEquals("[Default Applications]\nimage/png=eog.desktop\n",
            DefaultFileManager.without("[Default Applications]\ninode/directory=" + US + "\nimage/png=eog.desktop\n",
                  US));
   }
}
