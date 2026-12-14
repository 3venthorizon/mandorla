package com.devlambda.mandorla.core.panel;

public enum Side {
   LEFT, RIGHT;

   public Side opposite() {
      return this == LEFT ? RIGHT : LEFT;
   }
}
