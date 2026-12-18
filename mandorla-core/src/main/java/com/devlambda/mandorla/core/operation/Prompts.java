package com.devlambda.mandorla.core.operation;

import com.devlambda.mandorla.core.fs.UnixAttributes;
import com.devlambda.mandorla.core.panel.Side;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.function.Function;

/// Questions to the user, asked in the panel on `side`. All methods are called on the UI thread and return at once.
public interface Prompts {

   /// `problem` describes what is wrong with a name, or is empty when the name can be accepted.
   void name(Side side, String title, String initial, Function<String, Optional<String>> problem,
         Consumer<String> accepted);

   void confirm(Side side, String question, String detail, String action, Runnable accepted);

   /// Like `confirm`, for what cannot be undone: must look different and not be answered by a habitual Enter.
   void confirmPermanent(Side side, String question, String detail, String action, Runnable accepted);

   /// `current` holds the attributes of each file. Called back only if something is to be changed.
   void permissions(Side side, String title, List<UnixAttributes> current, Consumer<AttributeChange> accepted);

   /// Asks for a new modified time. `current` is that of the file, or of one of several.
   void modified(Side side, String title, Instant current, Consumer<Instant> accepted);

   /// Tells the user that something did not work.
   void notice(Side side, String title, String detail);

   /// Tells the user about a result that is not visible otherwise.
   void success(Side side, String title, String detail);

   /// Completes `answer`, or withdraws the question when someone else completes it (the job was cancelled).
   void conflict(Side side, Conflict conflict, CompletableFuture<Decision> answer);
}
