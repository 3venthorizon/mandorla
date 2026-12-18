package com.devlambda.mandorla.core.operation;

import com.devlambda.mandorla.core.panel.Side;

import java.io.IOException;
import java.nio.file.AccessDeniedException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;

/// One operation and its progress. Written by the worker, readable from any thread.
public final class Job {

   private final Kind kind;
   private final Side side;
   private final List<Path> sources;
   private final Path target;
   private final String name;
   private final Job original;
   private final Set<Path> permanent;
   private final AttributeChange change;
   private final PropertyChange property;
   private final List<Step> steps = new ArrayList<>();
   private final AtomicLong done = new AtomicLong();
   private final AtomicLong total = new AtomicLong();
   private final List<Failure> failures = new CopyOnWriteArrayList<>();
   private volatile boolean cancelled;

   private Job(Kind kind, Side side, List<Path> sources, Path target, String name) {
      this(kind, side, sources, target, name, null, Set.of(), null, null);
   }

   private Job(Kind kind, Side side, List<Path> sources, Path target, String name, Job original,
         Set<Path> permanent, AttributeChange change, PropertyChange property) {
      this.kind = kind;
      this.side = side;
      this.sources = List.copyOf(sources);
      this.target = target;
      this.name = name;
      this.original = original;
      this.permanent = Set.copyOf(permanent);
      this.change = change;
      this.property = property;
   }

   public static Job copy(Side from, List<Path> sources, Path target) {
      return new Job(Kind.COPY, from, sources, target, null);
   }

   public static Job move(Side from, List<Path> sources, Path target) {
      return new Job(Kind.MOVE, from, sources, target, null);
   }

   public static Job trash(Side side, List<Path> sources) {
      return new Job(Kind.TRASH, side, sources, null, null);
   }

   public static Job delete(Side side, List<Path> sources) {
      return new Job(Kind.DELETE, side, sources, null, null);
   }

   public static Job newFolder(Side side, Path parent, String name) {
      return new Job(Kind.NEW_FOLDER, side, List.of(), parent, name);
   }

   public static Job rename(Side side, Path source, String name) {
      return new Job(Kind.RENAME, side, List.of(source), source.getParent(), name);
   }

   public static Job attributes(Side side, List<Path> sources, AttributeChange change) {
      return new Job(Kind.ATTRIBUTES, side, sources, null, null, null, Set.of(), change, null);
   }

   public static Job properties(Side side, List<Path> sources, PropertyChange change) {
      return new Job(Kind.PROPERTIES, side, sources, null, null, null, Set.of(), null, change);
   }

   /// `permanent` holds the copies the user agreed to delete for good, because the trash cannot take them.
   static Job undo(Side side, Job original, Set<Path> permanent) {
      boolean returns = original.kind == Kind.MOVE || original.kind == Kind.RENAME;
      Path source = original.sources.isEmpty() ? null : original.sources.getFirst();
      boolean stayed = original.kind == Kind.ATTRIBUTES || original.kind == Kind.PROPERTIES;
      return new Job(Kind.UNDO, side, original.sources, returns || stayed ? source.getParent() : original.target,
            returns ? source.getFileName().toString() : null, original, permanent, null, null);
   }

   public Kind kind() {
      return kind;
   }

   /// The side the job was started from.
   public Side side() {
      return side;
   }

   public List<Path> sources() {
      return sources;
   }

   /// The folder that receives the result, or where an undone job shows; null for `TRASH`, `DELETE`,
   /// `ATTRIBUTES` and `PROPERTIES`.
   public Path target() {
      return target;
   }

   /// The name of the result, for `NEW_FOLDER`, `RENAME` and some `UNDO` only; otherwise null.
   public String name() {
      return name;
   }

   /// The job that this one undoes; null unless it is an `UNDO`.
   public Job original() {
      return original;
   }

   Set<Path> permanent() {
      return permanent;
   }

   AttributeChange change() {
      return change;
   }

   PropertyChange property() {
      return property;
   }

   /// What was done so far, in order. For the worker while the job runs, for the UI thread afterwards.
   List<Step> steps() {
      return steps;
   }

   public double progress() {
      long all = total.get();
      return all <= 0 ? 0 : Math.min(1, (double) done.get() / all);
   }

   public List<Failure> failures() {
      return List.copyOf(failures);
   }

   public boolean cancelled() {
      return cancelled;
   }

   public boolean succeeded() {
      return !cancelled && failures.isEmpty();
   }

   void cancel() {
      cancelled = true;
   }

   /// An interrupt (the app is closing) counts as cancelling, otherwise every remaining file would fail in turn.
   void checkCancelled() {
      if (cancelled || Thread.currentThread().isInterrupted()) throw new CancellationException();
   }

   void addTotal(long amount) {
      total.addAndGet(amount);
   }

   void advance(long amount) {
      done.addAndGet(amount);
   }

   void fail(Path path, Exception reason) {
      failures.add(new Failure(path, describe(reason)));
   }

   private static String describe(Exception e) {
      return switch (e) {
         case AccessDeniedException _ -> "Access denied, or in use by another program";
         case FileAlreadyExistsException _ -> "This name already exists";
         case NoSuchFileException _ -> "No longer exists";
         case IOException io when io.getMessage() != null -> io.getMessage();
         default -> e.toString();
      };
   }

   /// `DELETE` is permanent, `TRASH` is not.
   public enum Kind { COPY, MOVE, TRASH, DELETE, NEW_FOLDER, RENAME, ATTRIBUTES, PROPERTIES, UNDO }

   public record Failure(Path path, String reason) {
   }
}
