package com.devlambda.mandorla.core.panel;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

class WorkspaceTest {

   private final Fixture fx = new Fixture();
   private final Workspace workspace = new Workspace(fx.panel(), fx.panel());

   @Test
   void switchingNotifiesAndFlipsTheTarget() {
      List<Side> seen = new ArrayList<>();
      workspace.onActiveChanged(seen::add);
      workspace.switchActive();
      assertEquals(List.of(Side.RIGHT), seen);
      assertSame(workspace.panel(Side.LEFT), workspace.inactive());
   }

   @Test
   void activatingTheActiveSideIsSilent() {
      List<Side> seen = new ArrayList<>();
      workspace.onActiveChanged(seen::add);
      workspace.activate(Side.LEFT);
      assertEquals(List.of(), seen);
   }

   @Test
   void swapAndMirror() {
      var a = fx.dir("/a");
      var b = fx.dir("/b");
      workspace.panel(Side.LEFT).navigate(a);
      workspace.panel(Side.RIGHT).navigate(b);
      workspace.swapLocations();
      assertEquals(b, workspace.panel(Side.LEFT).location());
      assertEquals(a, workspace.panel(Side.RIGHT).location());
      workspace.mirror();
      assertEquals(b, workspace.panel(Side.RIGHT).location());
   }
}
