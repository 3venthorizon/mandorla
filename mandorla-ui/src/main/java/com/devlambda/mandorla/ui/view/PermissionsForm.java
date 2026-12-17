package com.devlambda.mandorla.ui.view;

import com.devlambda.mandorla.core.fs.UnixAttributes;
import com.devlambda.mandorla.core.operation.AttributeChange;
import com.devlambda.mandorla.ui.View;
import javafx.css.PseudoClass;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.GridPane;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Function;

/// Who may read, write and run, as buttons and as a number that follow each other, and the owner and group.
/// Where several files differ, the field or button says so, and they keep what they have unless it is changed.
final class PermissionsForm implements View {

   private static final PseudoClass MIXED = PseudoClass.getPseudoClass("mixed");
   private static final int BITS = 12;
   private static final int PLAIN_BITS = 9;
   private static final List<String> WHO = List.of("Others", "Group", "Owner");
   private static final List<String> MAY = List.of("Run", "Write", "Read");

   private final GridPane root = new GridPane();
   /// Per bit, from the lowest: null where the files differ.
   private final Boolean[] initial = new Boolean[BITS];
   private final Boolean[] now = new Boolean[BITS];
   private final List<ToggleButton> buttons = new ArrayList<>();
   private final TextField mode = new TextField();
   private final Label symbolic = new Label();
   private final Optional<String> initialOwner;
   private final Optional<String> initialGroup;
   private final TextField owner;
   private final TextField group;
   private boolean updating;

   PermissionsForm(List<UnixAttributes> current) {
      for (int i = 0; i < BITS; i++) {
         int bit = i;
         initial[i] = common(current, a -> (a.mode() >> bit & 1) == 1).orElse(null);
         now[i] = initial[i];
      }
      initialOwner = common(current, UnixAttributes::owner);
      initialGroup = common(current, UnixAttributes::group);
      owner = field(initialOwner);
      group = field(initialGroup);
      mode.getStyleClass().add("permission-mode");
      symbolic.getStyleClass().add("permission-symbols");
      root.getStyleClass().add("permissions");
      for (int i = 0; i < PLAIN_BITS; i++) {
         buttons.add(button(i));
      }
      for (int column = 0; column < MAY.size(); column++) {
         Label title = new Label(MAY.get(MAY.size() - 1 - column));
         title.getStyleClass().add("permission-title");
         root.add(title, column + 2, 0);
      }
      row(1, 2, owner);
      row(2, 1, group);
      row(3, 0, null);
      root.addRow(4, new Label("Mode"), mode);
      root.add(symbolic, 2, 4, 3, 1);
      mode.textProperty().addListener((o, was, text) -> typed(text));
      show(true);
   }

   @Override
   public Node node() {
      return root;
   }

   Node focusTarget() {
      return mode;
   }

   Optional<String> problem() {
      boolean untouched = mode.getText().isEmpty() && mixed();
      return untouched || valid(mode.getText()) ? Optional.empty()
            : Optional.of("The mode has three or four digits from 0 to 7");
   }

   AttributeChange change() {
      int set = 0;
      int clear = 0;
      for (int i = 0; i < BITS; i++) {
         if (now[i] != null && !now[i].equals(initial[i])) {
            set |= now[i] ? 1 << i : 0;
            clear |= now[i] ? 0 : 1 << i;
         }
      }
      return new AttributeChange(set, clear, changed(owner, initialOwner), changed(group, initialGroup));
   }

   private void row(int row, int who, TextField field) {
      root.add(new Label(WHO.get(who)), 0, row);
      if (field != null) {
         root.add(field, 1, row);
      }
      for (int may = 0; may < MAY.size(); may++) {
         root.add(buttons.get(who * 3 + may), 4 - may, row);
      }
   }

   private ToggleButton button(int bit) {
      ToggleButton button = new ToggleButton("xwr".substring(bit % 3, bit % 3 + 1));
      button.getStyleClass().setAll("permission");
      button.setTooltip(new Tooltip(WHO.get(bit / 3) + ": " + MAY.get(bit % 3).toLowerCase(Locale.ROOT)));
      button.setOnAction(e -> pressed(bit));
      return button;
   }

   private void pressed(int bit) {
      now[bit] = now[bit] == null || !now[bit];
      show(true);
   }

   /// Three digits leave the special bits alone, as `chmod` does for folders.
   private void typed(String text) {
      if (updating || !valid(text)) {
         return;
      }
      int value = Integer.parseInt(text, 8);
      for (int i = 0; i < (text.length() == 3 ? PLAIN_BITS : BITS); i++) {
         now[i] = (value >> i & 1) == 1;
      }
      show(false);
   }

   private void show(boolean updateText) {
      int value = 0;
      for (int i = 0; i < BITS; i++) {
         value |= Boolean.TRUE.equals(now[i]) ? 1 << i : 0;
      }
      for (int i = 0; i < PLAIN_BITS; i++) {
         buttons.get(i).setSelected(Boolean.TRUE.equals(now[i]));
         buttons.get(i).pseudoClassStateChanged(MIXED, now[i] == null);
      }
      symbolic.setText(mixed() ? "" : UnixAttributes.symbolic(value));
      if (updateText) {
         updating = true;
         mode.setPromptText(mixed() ? "differ" : "");
         mode.setText(mixed() ? "" : UnixAttributes.octal(value));
         updating = false;
      }
   }

   private boolean mixed() {
      for (int i = 0; i < PLAIN_BITS; i++) {
         if (now[i] == null) {
            return true;
         }
      }
      return false;
   }

   private static boolean valid(String text) {
      return text.matches("[0-7]{3,4}");
   }

   private static TextField field(Optional<String> value) {
      TextField field = new TextField(value.orElse(""));
      field.setPromptText(value.isEmpty() ? "differ" : "");
      field.getStyleClass().add("permission-name");
      return field;
   }

   /// An emptied field means no change, as every file has an owner and a group.
   private static Optional<String> changed(TextField field, Optional<String> initial) {
      return Optional.of(field.getText().strip()).filter(t -> !t.isEmpty() && !t.equals(initial.orElse("")));
   }

   private static <T> Optional<T> common(List<UnixAttributes> all, Function<UnixAttributes, T> value) {
      List<T> values = all.stream().map(value).distinct().toList();
      return values.size() == 1 ? Optional.of(values.getFirst()) : Optional.empty();
   }
}
