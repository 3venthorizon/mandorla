package com.devlambda.mandorla.core.server;

import com.devlambda.mandorla.core.panel.Side;

import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;

/// Questions about servers, asked in the panel on `side`. All methods are called on the UI thread and return at once.
/// A question waits its turn if another one is open, and is always answered.
public interface ServerPrompts {

   /// Offers the servers used before, and to type another one. `problem` describes what is wrong with that, if
   /// anything. Does nothing if another question is open.
   void server(Side side, List<Server> known, Function<String, Optional<String>> problem, Consumer<String> chosen,
         Consumer<Server> forgotten);

   /// `careful`: not to be answered by a habitual Enter.
   void ask(Side side, Question question, boolean careful, Consumer<Boolean> answer);

   /// Asks for text that nobody may read along. Empty when refused.
   void secret(Side side, Question question, String hint, Consumer<Optional<String>> answer);

   /// Says what is going on until the result is run. `cancelled` runs when the user does not want to wait.
   Runnable busy(Side side, String title, Runnable cancelled);

   /// `accept` and `refuse` are the names of the two answers.
   record Question(String title, String detail, String accept, String refuse) {
   }
}
