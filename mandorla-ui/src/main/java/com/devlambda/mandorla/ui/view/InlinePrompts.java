package com.devlambda.mandorla.ui.view;

import com.devlambda.mandorla.core.fs.FileEntry;
import com.devlambda.mandorla.core.fs.UnixAttributes;
import com.devlambda.mandorla.core.operation.AttributeChange;
import com.devlambda.mandorla.core.operation.Conflict;
import com.devlambda.mandorla.core.operation.Decision;
import com.devlambda.mandorla.core.operation.Decision.Choice;
import com.devlambda.mandorla.core.operation.Prompts;
import com.devlambda.mandorla.core.panel.Side;
import com.devlambda.mandorla.ui.Formats;
import com.devlambda.mandorla.ui.icon.IconSet;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputControl;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;

import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.function.Function;

/// Asks questions in a card at the bottom of the panel they are about, leaving the rest of the window usable.
/// Each panel shows one card at a time; further ones wait.
public final class InlinePrompts implements Prompts {

   private final IconSet icons;
   private final Map<Side, StackPane> slots = new EnumMap<>(Side.class);
   private final Map<Side, Deque<PromptCard>> waiting = new EnumMap<>(Side.class);
   private Runnable onClosed = () -> { };

   public InlinePrompts(IconSet icons) {
      this.icons = icons;
      for (Side side : Side.values()) {
         StackPane slot = new StackPane();
         slot.getStyleClass().add("prompt-slot");
         slot.setPickOnBounds(false);
         slot.setAlignment(Pos.BOTTOM_CENTER);
         slots.put(side, slot);
         waiting.put(side, new ArrayDeque<>());
      }
   }

   /// The layer a panel view puts over its file list.
   public Node slot(Side side) {
      return slots.get(side);
   }

   public void setOnClosed(Runnable onClosed) {
      this.onClosed = onClosed;
   }

   /// Moves the keyboard to the open card; false if there is none.
   public boolean focus(Side side) {
      Optional<PromptCard> open = open(side);
      open.ifPresent(PromptCard::focus);
      return open.isPresent();
   }

   @Override
   public void name(Side side, String title, String initial, Function<String, Optional<String>> problem,
         Consumer<String> accepted) {
      if (focus(side)) return;
      PromptCard card = new PromptCard(icons, initial.isEmpty() ? "folderPlus" : "rename", title);
      TextField field = new TextField(initial);
      Label error = new Label();
      error.getStyleClass().add("prompt-error");
      card.add(field, error);
      card.setFocusTarget(field);
      field.textProperty().addListener((o, was, now) -> error.setText(""));
      Runnable accept = () -> acceptName(side, card, field.getText(), problem, error, accepted);
      card.option("check", "OK", KeyCode.ENTER, accept).getStyleClass().add("primary");
      card.option("close", "Cancel", KeyCode.ESCAPE, () -> close(side, card));
      open(side, card);
      int dot = initial.lastIndexOf('.');
      field.selectRange(0, dot > 0 ? dot : initial.length());
   }

   @Override
   public void confirm(Side side, String question, String detail, String action, Runnable accepted) {
      if (focus(side)) return;
      PromptCard card = new PromptCard(icons, "trash", question);
      card.add(new Label(detail));
      card.option("check", action, KeyCode.ENTER, () -> closeThen(side, card, accepted))
            .getStyleClass().add("primary");
      card.option("close", "Cancel", KeyCode.ESCAPE, () -> close(side, card));
      open(side, card);
   }

   @Override
   public void confirmPermanent(Side side, String question, String detail, String action, Runnable accepted) {
      if (focus(side)) return;
      PromptCard card = new PromptCard(icons, "warning", question);
      card.node().getStyleClass().add("danger");
      card.add(new Label(detail));
      card.option("trash", action, KeyCode.D, () -> closeThen(side, card, accepted))
            .getStyleClass().add("primary");
      card.option("close", "Cancel", KeyCode.ESCAPE, () -> close(side, card));
      open(side, card);
   }

   @Override
   public void permissions(Side side, String title, List<UnixAttributes> current,
         Consumer<AttributeChange> accepted) {
      if (focus(side)) return;
      PromptCard card = new PromptCard(icons, "lock", title);
      PermissionsForm form = new PermissionsForm(current);
      Label error = new Label();
      error.getStyleClass().add("prompt-error");
      card.add(form.node(), error);
      card.setFocusTarget(form.focusTarget());
      card.option("check", "OK", KeyCode.ENTER, () -> acceptPermissions(side, card, form, error, accepted))
            .getStyleClass().add("primary");
      card.option("close", "Cancel", KeyCode.ESCAPE, () -> close(side, card));
      open(side, card);
   }

   @Override
   public void modified(Side side, String title, Instant current, Consumer<Instant> accepted) {
      if (focus(side)) return;
      PromptCard card = new PromptCard(icons, "clock", title);
      String initial = Formats.editableDateTime(current);
      TextField field = new TextField(initial);
      field.setPromptText(Formats.EDITABLE_DATE_TIME);
      Label error = new Label();
      error.getStyleClass().add("prompt-error");
      card.add(field, error);
      card.setFocusTarget(field);
      field.textProperty().addListener((o, was, now) -> error.setText(""));
      Runnable accept = () -> acceptTime(side, card, field.getText(), error, accepted);
      card.option("check", "OK", KeyCode.ENTER, accept).getStyleClass().add("primary");
      card.option("close", "Cancel", KeyCode.ESCAPE, () -> close(side, card));
      open(side, card);
      field.selectAll();
   }

   private void acceptTime(Side side, PromptCard card, String text, Label error, Consumer<Instant> accepted) {
      Optional<Instant> time = Formats.parseDateTime(text);
      if (time.isEmpty()) error.setText("Write it as " + Formats.EDITABLE_DATE_TIME);
      else closeThen(side, card, () -> accepted.accept(time.get()));
   }

   private void acceptPermissions(Side side, PromptCard card, PermissionsForm form, Label error,
         Consumer<AttributeChange> accepted) {
      error.setText(form.problem().orElse(""));
      if (form.problem().isPresent()) return;
      close(side, card);
      if (!form.change().isEmpty()) accepted.accept(form.change());
   }

   @Override
   public void notice(Side side, String title, String detail) {
      inform(side, "warning", title, detail);
   }

   @Override
   public void success(Side side, String title, String detail) {
      inform(side, "check", title, detail);
   }

   /// Unlike a question it does not give way to an open card, but waits behind it.
   private void inform(Side side, String icon, String title, String detail) {
      PromptCard card = new PromptCard(icons, icon, title);
      card.add(text(detail));
      card.option("close", "Close", KeyCode.ESCAPE, () -> close(side, card)).getStyleClass().add("primary");
      open(side, card);
   }

   @Override
   public void conflict(Side side, Conflict conflict, CompletableFuture<Decision> answer) {
      PromptCard card = new PromptCard(icons, "warning", conflict.incoming().name() + " already exists");
      GridPane versions = new GridPane();
      versions.getStyleClass().add("versions");
      version(versions, 0, "New", conflict.incoming(), conflict.existing());
      version(versions, 1, "Existing", conflict.existing(), conflict.incoming());
      card.add(versions);
      card.option("copy", "Keep both", KeyCode.K, () -> decide(card, answer, Choice.KEEP_BOTH))
            .getStyleClass().add("primary");
      if (conflict.replaceable()) card.option("swap", "Replace", KeyCode.R, () -> decide(card, answer, Choice.REPLACE));
      card.option("arrowRight", "Skip", KeyCode.S, () -> decide(card, answer, Choice.SKIP));
      card.option("close", "Stop", KeyCode.ESCAPE, () -> answer.complete(Decision.CANCEL));
      card.toggle("Same for all", KeyCode.A);
      open(side, card);
      answer.whenComplete((d, e) -> close(side, card));
   }

   private static void decide(PromptCard card, CompletableFuture<Decision> answer, Choice choice) {
      answer.complete(new Decision(choice, card.toggled()));
   }

   private static void version(GridPane grid, int row, String title, FileEntry entry, FileEntry compared) {
      Label size = new Label(entry.directory() ? "Folder" : Formats.size(entry.size()));
      Label date = new Label(Formats.dateTime(entry.modified()));
      if (entry.modified().isAfter(compared.modified())) date.getStyleClass().add("newer");
      grid.addRow(row, new Label(title), size, date);
   }

   private void acceptName(Side side, PromptCard card, String name, Function<String, Optional<String>> problem,
         Label error, Consumer<String> accepted) {
      Optional<String> wrong = problem.apply(name);
      if (wrong.isPresent()) error.setText(wrong.get());
      else closeThen(side, card, () -> accepted.accept(name));
   }

   private void closeThen(Side side, PromptCard card, Runnable action) {
      close(side, card);
      action.run();
   }

   static Label text(String text) {
      Label label = new Label(text);
      label.setWrapText(true);
      label.setMinHeight(Region.USE_PREF_SIZE);
      return label;
   }

   private Optional<PromptCard> open(Side side) {
      return Optional.ofNullable(waiting.get(side).peek());
   }

   void open(Side side, PromptCard card) {
      waiting.get(side).add(card);
      if (open(side).orElseThrow() == card) reveal(side, card);
   }

   private void reveal(Side side, PromptCard card) {
      slots.get(side).getChildren().setAll(card.node());
      if (!answering(side.opposite()) && !typingElsewhere(side)) card.focus();
   }

   /// Whether the user is busy with the card on this side: a conflict that comes up must not catch those keys.
   private boolean answering(Side side) {
      Node focused = focusOwner(side);
      return PromptCard.contains(focused) && open(side).filter(c -> c.holds(focused)).isPresent();
   }

   /// In the command palette, for example.
   private boolean typingElsewhere(Side side) {
      Node focused = focusOwner(side);
      return focused instanceof TextInputControl && !PromptCard.contains(focused);
   }

   private Node focusOwner(Side side) {
      Scene scene = slots.get(side).getScene();
      return scene == null ? null : scene.getFocusOwner();
   }

   void close(Side side, PromptCard card) {
      boolean shown = open(side).filter(c -> c == card).isPresent();
      waiting.get(side).remove(card);
      if (shown) {
         slots.get(side).getChildren().clear();
         open(side).ifPresentOrElse(next -> reveal(side, next), () -> closedLast(side));
      }
   }

   private void closedLast(Side side) {
      if (!typingElsewhere(side) && !focus(side.opposite())) onClosed.run();
   }
}
