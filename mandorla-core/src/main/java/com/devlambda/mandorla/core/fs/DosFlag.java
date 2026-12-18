package com.devlambda.mandorla.core.fs;

/// The attributes of the `dos` view that a user may change. Linux has this view too, kept in extended
/// attributes that nothing else there reads, so it counts only where there are no POSIX permissions.
public enum DosFlag {

   READ_ONLY("readonly", "Read-only"),
   HIDDEN("hidden", "Hidden"),
   SYSTEM("system", "System"),
   ARCHIVE("archive", "Archive");

   private final String attribute;
   private final String label;

   DosFlag(String attribute, String label) {
      this.attribute = attribute;
      this.label = label;
   }

   /// For `Files.setAttribute`.
   public String attribute() {
      return "dos:" + attribute;
   }

   public String label() {
      return label;
   }
}
