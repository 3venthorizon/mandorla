package com.devlambda.mandorla.core.operation;

import java.util.Optional;

/// What to change of the Unix attributes. Bits in neither `set` nor `clear` stay as they are in each file.
public record AttributeChange(int set, int clear, Optional<String> owner, Optional<String> group) {

   public boolean isEmpty() {
      return !changesMode() && owner.isEmpty() && group.isEmpty();
   }

   boolean changesMode() {
      return (set | clear) != 0;
   }

   int applyTo(int mode) {
      return mode & ~clear | set;
   }
}
