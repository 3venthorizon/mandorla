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
import javafx.stage.FileChooser;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Consumer;

/// The questions about servers, as cards like those of `InlinePrompts`, with which they share the places.
public final class ServerCards implements ServerPrompts {

   private final InlinePrompts cards;
   private final IconSet icons;
   private final Path keyFolder;

   /// `keyFolder` is where the user most likely has key files. It need not exist.
   public ServerCards(InlinePrompts cards, IconSet icons, Path keyFolder) {
      this.cards = cards;
      this.icons = icons;
      this.keyFolder = keyFolder;
   }

   @Override
   public void server(Side side, List<Server> known, BiFunction<String, String, Optional<String>> problem,
         BiConsumer<String, String> chosen, Consumer<Server> forgotten) {
      if (cards.focus(side)) return;
      PromptCard card = new PromptCard(icons, "server", "Connect to server");
      VBox rows = new VBox();
      rows.getStyleClass().add("servers");
      for (Server server : known) {
         rows.getChildren().add(row(server, () -> finish(side, card, () -> chosen.accept(server.toString(), "")),
               forgotten));
      }
      TextField field = new TextField();
      field.setPromptText("user@host or ftp://user@host");
      TextField keyFile = new TextField();
      keyFile.setPromptText("Key file for SFTP, if not a usual one");
      Label error = new Label();
      error.getStyleClass().add("prompt-error");
      field.textProperty().addListener((o, was, now) -> error.setText(""));
      keyFile.textProperty().addListener((o, was, now) -> error.setText(""));
      if (!known.isEmpty()) card.add(rows);
      card.add(field, keyRow(card, keyFile), error);
      card.setFocusTarget(field);
      Runnable typed = () -> acceptTyped(side, card, field.getText(), keyFile.getText(), problem, error, chosen);
      card.option("check", "Connect", KeyCode.ENTER, () -> pressFocused(card, typed)).getStyleClass().add("primary");
      card.option("close", "Cancel", KeyCode.ESCAPE, () -> cards.close(side, card));
      cards.open(side, card);
   }

   private HBox keyRow(PromptCard card, TextField keyFile) {
      HBox.setHgrow(keyFile, Priority.ALWAYS);
      Button browse = new Button(null, icons.icon("folder", 16));
      browse.getStyleClass().add("server-browse");
      browse.setTooltip(new Tooltip("Choose a key file"));
      browse.setOnAction(e -> browse(card, keyFile));
      HBox row = new HBox(keyFile, browse);
      row.getStyleClass().add("server-key");
      return row;
   }

   private void browse(PromptCard card, TextField keyFile) {
      FileChooser chooser = new FileChooser();
      chooser.setTitle("Choose a key file");
      if (Files.isDirectory(keyFolder)) chooser.setInitialDirectory(keyFolder.toFile());
      File chosen = chooser.showOpenDialog(card.node().getScene().getWindow());
      if (chosen == null) return;
      keyFile.setText(chosen.getPath());
      card.focus();
   }

   private void acceptTyped(Side side, PromptCard card, String text, String keyFile,
         BiFunction<String, String, Optional<String>> problem, Label error, BiConsumer<String, String> chosen) {
      error.setText(problem.apply(text, keyFile).orElse(""));
      if (error.getText().isEmpty()) finish(side, card, () -> chosen.accept(text, keyFile));
   }

   /// Enter presses the button reached with Tab, if any.
   private static void pressFocused(PromptCard card, Runnable otherwise) {
      Node focused = card.node().getScene() == null ? null : card.node().getScene().getFocusOwner();
      if (focused instanceof Button button && card.holds(button)) button.fire();
      else otherwise.run();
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
