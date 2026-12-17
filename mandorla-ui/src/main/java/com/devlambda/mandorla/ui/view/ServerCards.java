package com.devlambda.mandorla.ui.view;

import com.devlambda.mandorla.core.panel.Side;
import com.devlambda.mandorla.core.server.Server;
import com.devlambda.mandorla.core.server.ServerPrompts;
import com.devlambda.mandorla.ui.icon.IconSet;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;

/// The questions about servers, as cards like those of `InlinePrompts`, with which they share the places.
public final class ServerCards implements ServerPrompts {

   private final InlinePrompts cards;
   private final IconSet icons;

   public ServerCards(InlinePrompts cards, IconSet icons) {
      this.cards = cards;
      this.icons = icons;
   }

   @Override
   public void server(Side side, List<Server> known, Function<String, Optional<String>> problem,
         Consumer<String> chosen, Consumer<Server> forgotten) {
      if (cards.focus(side)) return;
      PromptCard card = new PromptCard(icons, "server", "Connect to server");
      VBox rows = new VBox();
      rows.getStyleClass().add("servers");
      for (Server server : known) {
         rows.getChildren().add(row(server, () -> finish(side, card, () -> chosen.accept(server.toString())),
               forgotten));
      }
      TextField field = new TextField();
      field.setPromptText("user@host");
      Label error = new Label();
      error.getStyleClass().add("prompt-error");
      field.textProperty().addListener((o, was, now) -> error.setText(""));
      if (!known.isEmpty()) card.add(rows);
      card.add(field, error);
      card.setFocusTarget(field);
      Runnable typed = () -> acceptTyped(side, card, field.getText(), problem, error, chosen);
      card.option("check", "Connect", KeyCode.ENTER, () -> pressFocused(rows, typed)).getStyleClass().add("primary");
      card.option("close", "Cancel", KeyCode.ESCAPE, () -> cards.close(side, card));
      cards.open(side, card);
   }

   private void acceptTyped(Side side, PromptCard card, String text, Function<String, Optional<String>> problem,
         Label error, Consumer<String> chosen) {
      error.setText(problem.apply(text).orElse(""));
      if (error.getText().isEmpty()) finish(side, card, () -> chosen.accept(text));
   }

   /// Enter presses the server reached with Tab, if any.
   private static void pressFocused(VBox rows, Runnable otherwise) {
      Node focused = rows.getScene() == null ? null : rows.getScene().getFocusOwner();
      if (focused instanceof Button button && rows.getChildren().contains(button.getParent())) {
         button.fire();
      } else {
         otherwise.run();
      }
   }

   private Node row(Server server, Runnable choose, Consumer<Server> forgotten) {
      Button open = new Button(server.toString(), icons.icon("server", 16));
      open.getStyleClass().add("server-open");
      open.setMaxWidth(Double.MAX_VALUE);
      open.setOnAction(e -> choose.run());
      HBox.setHgrow(open, Priority.ALWAYS);
      Button forget = new Button(null, icons.icon("close", 12));
      forget.getStyleClass().add("server-forget");
      forget.setTooltip(new Tooltip("Forget"));
      forget.setFocusTraversable(false);
      HBox row = new HBox(open, forget);
      row.getStyleClass().add("server");
      forget.setOnAction(e -> forget(server, row, forgotten));
      return row;
   }

   private static void forget(Server server, HBox row, Consumer<Server> forgotten) {
      ((VBox) row.getParent()).getChildren().remove(row);
      forgotten.accept(server);
   }

   @Override
   public void ask(Side side, Question question, boolean careful, Consumer<Boolean> answer) {
      PromptCard card = new PromptCard(icons, careful ? "server" : "lock", question.title());
      card.add(InlinePrompts.text(question.detail()));
      card.option("check", question.accept(), careful ? KeyCode.T : KeyCode.ENTER,
            () -> finish(side, card, () -> answer.accept(true))).getStyleClass().add("primary");
      card.option("close", question.refuse(), KeyCode.ESCAPE,
            () -> finish(side, card, () -> answer.accept(false)));
      cards.open(side, card);
   }

   @Override
   public void secret(Side side, Question question, String hint, Consumer<Optional<String>> answer) {
      PromptCard card = new PromptCard(icons, "lock", question.title());
      if (!question.detail().isEmpty()) card.add(InlinePrompts.text(question.detail()));
      PasswordField field = new PasswordField();
      field.setPromptText(hint);
      card.add(field);
      card.setFocusTarget(field);
      card.option("check", question.accept(), KeyCode.ENTER,
            () -> finish(side, card, () -> answer.accept(Optional.of(field.getText()))))
            .getStyleClass().add("primary");
      card.option("close", question.refuse(), KeyCode.ESCAPE,
            () -> finish(side, card, () -> answer.accept(Optional.empty())));
      cards.open(side, card);
   }

   @Override
   public Runnable busy(Side side, String title, Runnable cancelled) {
      PromptCard card = new PromptCard(icons, "server", title + "…");
      card.option("close", "Cancel", KeyCode.ESCAPE, () -> finish(side, card, cancelled));
      cards.open(side, card);
      return () -> cards.close(side, card);
   }

   private void finish(Side side, PromptCard card, Runnable action) {
      cards.close(side, card);
      action.run();
   }
}
