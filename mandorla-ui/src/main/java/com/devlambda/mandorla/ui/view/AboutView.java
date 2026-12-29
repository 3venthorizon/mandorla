package com.devlambda.mandorla.ui.view;

import com.devlambda.mandorla.core.command.Command;
import com.devlambda.mandorla.core.command.CommandRegistry;
import com.devlambda.mandorla.core.command.DefaultCommands;
import com.devlambda.mandorla.ui.View;
import com.devlambda.mandorla.ui.icon.IconSet;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.input.Clipboard;
import javafx.scene.input.DataFormat;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Circle;
import javafx.scene.shape.FillRule;
import javafx.scene.shape.SVGPath;
import javafx.scene.transform.Scale;

import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;

/// The logo, and the card that opens below it: the version, the story of the app, and how to support it.
public final class AboutView implements View {

   static final String BITCOIN = "bc1qp729g02ctal8d4t7zdaeurraqeuxy3dw6eevex";

   private static final String SITE = "https://devlambda.co.za";
   private static final String PROJECT = "https://github.com/3venthorizon/mandorla";
   /// The same text is in README.md.
   private static final String STORY = """
         Mandorla is Italian for almond. It is the shape you get where two circles overlap. In old church art it \
         frames holy figures, and many see in it the place where heaven and earth meet. Here the two circles are two \
         folders, side by side, and the work happens in between: you copy, move and compare from one to the other.""";

   /// The logo of the site, from its `Logo.astro`: D, E and V, and the lambda in red.
   private static final String SITE_LETTERS = "M0 0h14a20 20 0 0 1 0 40H0ZM7 7v26h7a13 13 0 0 0 0-26Z"
         + "M42 0h24v7H42ZM45 16.5h18v7H45ZM42 33h24v7H42ZM72 0h7.5L91 29.7 102.5 0h7.5L94.5 40h-7Z";
   private static final String SITE_LAMBDA = "M118.58-14h11.5L151 40h-11.5L130 15.48 120.5 40H109L124.25.65Z";
   private static final double SITE_LOGO_SCALE = 0.4;

   private final IconSet icons;
   private final Consumer<String> browser;
   private final Button copy = new Button();
   private final Button opener = new Button(null, logo());
   private final Popover popover;

   /// `browser` opens a web address. `checkUpdates` is empty when the version is not known.
   public AboutView(CommandRegistry registry, String version, Consumer<String> browser,
         Optional<Runnable> checkUpdates, IconSet icons) {
      this.icons = icons;
      this.browser = browser;
      Command command = registry.find(DefaultCommands.ABOUT).orElseThrow();
      registry.register(command.implemented(w -> true, w -> toggle()));
      opener.getStyleClass().setAll("logo-button");
      opener.setTooltip(new Tooltip(command.tooltip()));
      // Not reachable with Tab, which switches panels.
      opener.setFocusTraversable(false);
      opener.setOnAction(e -> toggle());

      Label story = new Label(STORY);
      story.setWrapText(true);
      story.setMinHeight(Region.USE_PREF_SIZE);
      HBox links = new HBox(link("folder", "Project", PROJECT), link("clock", "What is new", PROJECT + "/releases"));
      links.getStyleClass().add("about-links");
      checkUpdates.ifPresent(check -> links.getChildren().add(checkLink(check)));
      VBox support = new VBox(new Label("It is free. A donation helps me to keep going."), address());
      support.getStyleClass().add("about-support");
      VBox card = new VBox(header(version), story, signature(), links, support);
      card.getStyleClass().add("about-card");
      card.addEventFilter(KeyEvent.KEY_PRESSED, this::pressed);
      popover = new Popover(card, opener, false, this::showCopy);
   }

   @Override
   public Node node() {
      return opener;
   }

   Popover popover() {
      return popover;
   }

   private void toggle() {
      popover.toggle();
   }

   private Node header(String version) {
      Label name = new Label("Mandorla Commander");
      name.getStyleClass().add("about-name");
      Label number = new Label(version);
      number.getStyleClass().add("about-version");
      VBox title = new VBox(name, number);
      HBox.setHgrow(title, Priority.ALWAYS);
      Button close = new Button(null, icons.icon("close", 14));
      close.getStyleClass().setAll("settings-close");
      close.setTooltip(new Tooltip("Close"));
      close.setOnAction(e -> popover.close());
      HBox header = new HBox(logo(), title, close);
      header.getStyleClass().add("about-header");
      return header;
   }

   private Node signature() {
      Button site = new Button(null, siteLogo());
      site.getStyleClass().setAll("about-site");
      site.setAccessibleText("DevLambda");
      site.setTooltip(new Tooltip(SITE));
      site.setOnAction(e -> browser.accept(SITE));
      HBox signature = new HBox(new Label("Dewald Pretorius"), site);
      signature.getStyleClass().add("about-signature");
      return signature;
   }

   private static Node siteLogo() {
      SVGPath letters = new SVGPath();
      letters.setContent(SITE_LETTERS);
      letters.setFillRule(FillRule.EVEN_ODD);
      letters.getStyleClass().add("site-letters");
      SVGPath lambda = new SVGPath();
      lambda.setContent(SITE_LAMBDA);
      lambda.getStyleClass().add("site-lambda");
      Group logo = new Group(letters, lambda);
      logo.getTransforms().add(new Scale(SITE_LOGO_SCALE, SITE_LOGO_SCALE));
      // The button's own layout does not count transforms, only a group around them does.
      return new Group(logo);
   }

   private static Node logo() {
      Circle left = new Circle(10, 10, 9);
      Circle right = new Circle(19, 10, 9);
      left.getStyleClass().add("logo-ring");
      right.getStyleClass().add("logo-ring");
      Pane logo = new Pane(left, right);
      logo.getStyleClass().add("logo");
      return logo;
   }

   private Button link(String icon, String label, String address) {
      Button link = new Button(label, icons.icon(icon, 14));
      link.getStyleClass().add("about-link");
      link.setTooltip(new Tooltip(address));
      link.setOnAction(e -> browser.accept(address));
      return link;
   }

   private Button checkLink(Runnable check) {
      Button link = new Button("Check for updates", icons.icon("download", 14));
      link.getStyleClass().add("about-link");
      link.setOnAction(e -> checkNow(check));
      return link;
   }

   private void checkNow(Runnable check) {
      popover.close();
      check.run();
   }

   /// Shortened, but copied whole.
   private Node address() {
      Label coin = new Label("Bitcoin");
      Label value = new Label(BITCOIN.substring(0, 12) + "…" + BITCOIN.substring(BITCOIN.length() - 10));
      value.getStyleClass().add("about-address");
      value.setTooltip(new Tooltip(BITCOIN));
      value.setMaxWidth(Double.MAX_VALUE);
      HBox.setHgrow(value, Priority.ALWAYS);
      copy.getStyleClass().setAll("settings-close");
      copy.setTooltip(new Tooltip("Copy the address"));
      copy.setOnAction(e -> copyAddress());
      HBox row = new HBox(coin, value, copy);
      row.getStyleClass().add("about-coin");
      return row;
   }

   private void copyAddress() {
      Clipboard.getSystemClipboard().setContent(Map.of(DataFormat.PLAIN_TEXT, BITCOIN));
      copy.setGraphic(icons.icon("check", 14));
   }

   /// Each time the card opens, as if nothing had been copied.
   private void showCopy() {
      copy.setGraphic(icons.icon("copy", 14));
   }

   private void pressed(KeyEvent event) {
      if (event.getCode() == KeyCode.ESCAPE) popover.close();
      else if (event.getCode() == KeyCode.ENTER && event.getTarget() instanceof ButtonBase button) button.fire();
      else return;
      event.consume();
   }
}
