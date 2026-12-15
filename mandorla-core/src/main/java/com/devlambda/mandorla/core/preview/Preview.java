package com.devlambda.mandorla.core.preview;

import java.util.List;

/// What can be shown of an entry without opening it in a program.
public sealed interface Preview {

   /// `complete` is false if only the beginning was read.
   record Text(List<String> lines, boolean complete) implements Preview {
   }

   /// An encoded picture file, to be turned clockwise by `rotation` degrees.
   record Picture(byte[] data, int rotation) implements Preview {
   }

   record Folder(int entries) implements Preview {
   }

   /// Nothing to show, and why.
   record None(String reason) implements Preview {
   }
}
