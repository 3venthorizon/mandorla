package com.devlambda.mandorla.core.panel;

/**
 * What changed in a {@link PanelState}; sent to {@link PanelListener}s after the state is updated.
 */
public enum PanelChange {
   LOCATION, ENTRIES, CURSOR, SORT, FILTER, LOADING, ERROR
}
