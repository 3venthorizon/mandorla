package com.devlambda.mandorla.core.tools;

import com.devlambda.mandorla.core.panel.Side;

public interface Clipboard {

   /// `side` is the panel the text came from, which may show that it was copied.
   void copy(Side side, String text);
}
