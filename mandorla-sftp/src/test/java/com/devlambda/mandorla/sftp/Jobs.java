package com.devlambda.mandorla.sftp;

import com.devlambda.mandorla.core.fs.NioAttributeEditor;
import com.devlambda.mandorla.core.operation.AttributeChange;
import com.devlambda.mandorla.core.operation.Conflict;
import com.devlambda.mandorla.core.operation.Decision;
import com.devlambda.mandorla.core.operation.Job;
import com.devlambda.mandorla.core.operation.OperationService;
import com.devlambda.mandorla.core.operation.Prompts;
import com.devlambda.mandorla.core.panel.Side;
import com.devlambda.mandorla.core.fs.UnixAttributes;

import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.function.Function;

/// Runs file operations at once, as the app does in the background. Every conflict gets the same answer.
final class Jobs implements Prompts {

   private final Decision answer;
   private final OperationService service;

   Jobs(Decision.Choice choice) {
      answer = new Decision(choice, false);
      service = new OperationService(Runnable::run, Runnable::run, Path::toAbsolutePath, new NioAttributeEditor(),
            this);
   }

   /// Returns what went wrong.
   List<String> run(Job job) {
      service.start(job);
      return job.failures().stream()
            .map(f -> f.path().getFileName() + ": " + f.reason())
            .toList();
   }

   @Override
   public void conflict(Side side, Conflict conflict, CompletableFuture<Decision> decision) {
      decision.complete(answer);
   }

   @Override
   public void name(Side side, String title, String initial, Function<String, Optional<String>> problem,
         Consumer<String> accepted) {
      throw new AssertionError(title);
   }

   @Override
   public void confirm(Side side, String question, String detail, String action, Runnable accepted) {
      throw new AssertionError(question);
   }

   @Override
   public void confirmPermanent(Side side, String question, String detail, String action, Runnable accepted) {
      throw new AssertionError(question);
   }

   @Override
   public void permissions(Side side, String title, List<UnixAttributes> current,
         Consumer<AttributeChange> accepted) {
      throw new AssertionError(title);
   }

   @Override
   public void modified(Side side, String title, Instant current, Consumer<Instant> accepted) {
      throw new AssertionError(title);
   }

   @Override
   public void notice(Side side, String title, String detail) {
      throw new AssertionError(title);
   }

   @Override
   public void success(Side side, String title, String detail) {
      throw new AssertionError(title);
   }
}
