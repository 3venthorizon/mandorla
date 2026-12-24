package com.devlambda.mandorla.core.update;

import java.net.URI;
import java.util.List;
import java.util.Optional;

/// `page` is where people read about it; `notes` are what it says there, in Markdown.
public record Release(Version version, URI page, String notes, List<Asset> assets) {

   public Release {
      assets = List.copyOf(assets);
   }

   public Optional<Asset> asset(String name) {
      return assets.stream()
            .filter(a -> a.name().equals(name))
            .findFirst();
   }
}
