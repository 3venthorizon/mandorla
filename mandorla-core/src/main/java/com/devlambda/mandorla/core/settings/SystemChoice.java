package com.devlambda.mandorla.core.settings;

import java.io.IOException;

/// A choice that the operating system keeps, not the settings, such as the program that Win+E opens. It is read
/// anew each time, as other programs can change it too. Reading and changing it may be slow.
public interface SystemChoice {

   /// As the settings show it.
   String name();

   String explanation();

   boolean isOn() throws IOException;

   void set(boolean on) throws IOException;
}
