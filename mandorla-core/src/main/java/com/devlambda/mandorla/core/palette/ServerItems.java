package com.devlambda.mandorla.core.palette;

import com.devlambda.mandorla.core.server.Server;
import com.devlambda.mandorla.core.server.ServerCommands;

import java.util.List;

/// The servers used before. Choosing one opens it in the active panel.
public final class ServerItems implements PaletteSource {

   private final ServerCommands servers;

   public ServerItems(ServerCommands servers) {
      this.servers = servers;
   }

   @Override
   public List<PaletteItem> items() {
      return servers.known().stream()
            .map(this::item)
            .toList();
   }

   @Override
   public List<PaletteItem> suggestions() {
      return items();
   }

   private PaletteItem item(Server server) {
      return new PaletteItem(server.toString(), "server", "Server", () -> servers.connect(server));
   }
}
