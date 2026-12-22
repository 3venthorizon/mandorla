package com.devlambda.mandorla.core.stats;

import com.devlambda.mandorla.core.fs.FileEntry;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.function.Function;

/// How long ago one of the times of an entry was, from 5 years or more to now. The scale is that of the logarithm of
/// the age, so that the last day takes as much room as the years before it.
final class AgeDimension extends ScaleDimension {

   private static final double MAX_HOURS = 5 * 8760;
   private static final double SPAN = Math.log10(MAX_HOURS + 1);

   private final Time time;
   private final Instant now;

   AgeDimension(Time time, Instant now) {
      this.time = time;
      this.now = now;
   }

   @Override
   public String id() {
      return time.name().toLowerCase(Locale.ROOT);
   }

   @Override
   public String label() {
      return time.label;
   }

   @Override
   public String prefix() {
      return time.label.toLowerCase(Locale.ROOT) + " ";
   }

   @Override
   OptionalDouble position(FileEntry entry) {
      return time.of.apply(entry)
            .filter(t -> !t.equals(Instant.EPOCH))
            .map(t -> OptionalDouble.of(1 - Math.log10(hours(t) + 1) / SPAN))
            .orElse(OptionalDouble.empty());
   }

   private double hours(Instant time) {
      return Math.max(0, Duration.between(time, now).toSeconds() / 3600.0);
   }

   @Override
   String range(double from, double to) {
      String newest = Measures.age(age(to));
      String oldest = Measures.age(age(from));
      if (to >= 1) return "in the last " + oldest;
      if (from <= 0) return "more than " + newest + " ago";
      return newest + " – " + oldest + " ago";
   }

   private static Duration age(double position) {
      return Duration.ofSeconds(Math.round((Math.pow(10, (1 - position) * SPAN) - 1) * 3600));
   }

   @Override
   String none() {
      return "time not known";
   }

   @Override
   public List<Tick> ticks() {
      return List.of(new Tick(0.5, "?"), at(MAX_HOURS, "5 y"), at(8760, "1 y"), at(720, "1 mo"), at(168, "1 wk"),
            at(24, "1 d"), at(0, "now"));
   }

   private static Tick at(double hours, String label) {
      return tick(1 - Math.log10(hours + 1) / SPAN, label);
   }

   enum Time {
      MODIFIED("Modified", e -> Optional.of(e.modified())),
      CREATED("Created", FileEntry::created),
      ACCESSED("Accessed", FileEntry::accessed);

      private final String label;
      private final Function<FileEntry, Optional<Instant>> of;

      Time(String label, Function<FileEntry, Optional<Instant>> of) {
         this.label = label;
         this.of = of;
      }
   }
}
