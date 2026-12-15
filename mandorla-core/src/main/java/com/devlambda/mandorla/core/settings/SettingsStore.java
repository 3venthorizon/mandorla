package com.devlambda.mandorla.core.settings;

import java.io.IOException;

public interface SettingsStore {

   /// Remembers nothing.
   SettingsStore NONE = new SettingsStore() {

      @Override
      public Settings load() {
         return Settings.DEFAULT;
      }

      @Override
      public void save(Settings settings) {
         return;
      }
   };

   /// Never fails: whatever is missing or unreadable gets its default.
   Settings load();

   void save(Settings settings) throws IOException;
}
