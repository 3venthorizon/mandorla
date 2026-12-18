package com.devlambda.mandorla.core.operation;

import com.devlambda.mandorla.core.fs.DosFlag;

import java.time.Instant;

/// A change made from the Properties pane, other than to the Unix attributes, which `AttributeChange` covers.
public sealed interface PropertyChange {

   record Flag(DosFlag flag, boolean on) implements PropertyChange {
   }

   record Modified(Instant time) implements PropertyChange {
   }
}
