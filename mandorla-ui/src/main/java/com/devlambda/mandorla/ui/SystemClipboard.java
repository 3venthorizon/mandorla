package com.devlambda.mandorla.ui;

import com.devlambda.mandorla.core.panel.Side;
import com.devlambda.mandorla.core.tools.Clipboard;
import javafx.scene.input.DataFormat;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/// Also tells a panel when text was copied from it, as copying shows nothing by itself.
public final class SystemClipboard implements Clipboard {

   private final Map<Side, List<Runnable>> listeners = new EnumMap<>(Side.class);

   @Override
   public void copy(Side side, String text) {
      javafx.scene.input.Clipboard.getSystemClipboard().setContent(Map.of(DataFormat.PLAIN_TEXT, text));
      listeners.getOrDefault(side, List.of()).forEach(Runnable::run);
   }

   public void onCopied(Side side, Runnable listener) {
      listeners.computeIfAbsent(side, s -> new ArrayList<>()).add(listener);
   }
}
