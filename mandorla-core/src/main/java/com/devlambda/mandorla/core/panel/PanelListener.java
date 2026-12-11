package com.devlambda.mandorla.core.panel;

/**
 * Receives changes of a {@link PanelState} on the panel's callback thread.
 */
@FunctionalInterface
public interface PanelListener {

   void changed(PanelState state, PanelChange change);
}
