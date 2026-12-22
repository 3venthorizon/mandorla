package com.devlambda.mandorla.core.settings;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/// What the user chose and the app has to follow at once. Used on the UI thread only, except for reading `editor`.
public final class Preferences {

   private final List<Runnable> listeners = new ArrayList<>();
   private Settings.Theme theme = Settings.DEFAULT.theme();
   private volatile Optional<Path> editor = Optional.empty();
   private boolean checkUpdates = Settings.DEFAULT.checkUpdates();
   private List<String> charts = List.of();

   public void onChanged(Runnable listener) {
      listeners.add(listener);
   }

   public Settings.Theme theme() {
      return theme;
   }

   public void setTheme(Settings.Theme newTheme) {
      if (theme != newTheme) {
         theme = Objects.requireNonNull(newTheme);
         changed();
      }
   }

   /// Empty to let the app find one.
   public Optional<Path> editor() {
      return editor;
   }

   public void setEditor(Optional<Path> newEditor) {
      if (!editor.equals(newEditor)) {
         editor = newEditor;
         changed();
      }
   }

   public boolean checkUpdates() {
      return checkUpdates;
   }

   public void setCheckUpdates(boolean check) {
      if (checkUpdates != check) {
         checkUpdates = check;
         changed();
      }
   }

   /// Ids of the statistics, in the order they are shown; empty for the first order.
   public List<String> charts() {
      return charts;
   }

   public void setCharts(List<String> order) {
      if (!charts.equals(order)) {
         charts = List.copyOf(order);
         changed();
      }
   }

   private void changed() {
      listeners.forEach(Runnable::run);
   }
}
