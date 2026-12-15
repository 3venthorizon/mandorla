package com.devlambda.mandorla.ui.view;

import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.Region;

/// A picture as large as the space allows, but never enlarged beyond its own size.
final class PictureView extends Region {

   private final ImageView view;
   private final double pictureWidth;
   private final double pictureHeight;
   private final boolean sideways;

   /// `rotation` is clockwise, a multiple of 90 degrees.
   PictureView(Image image, int rotation) {
      view = new ImageView(image);
      view.setRotate(rotation);
      view.setSmooth(true);
      sideways = rotation % 180 != 0;
      pictureWidth = sideways ? image.getHeight() : image.getWidth();
      pictureHeight = sideways ? image.getWidth() : image.getHeight();
      getStyleClass().add("picture");
      setMinSize(0, 0);
      getChildren().add(view);
   }

   String dimensions() {
      return Math.round(pictureWidth) + " × " + Math.round(pictureHeight);
   }

   /// The available space decides, not the picture.
   @Override
   protected double computePrefWidth(double height) {
      return 0;
   }

   @Override
   protected double computePrefHeight(double width) {
      return 0;
   }

   @Override
   protected void layoutChildren() {
      double availableWidth = getWidth() - getInsets().getLeft() - getInsets().getRight();
      double availableHeight = getHeight() - getInsets().getTop() - getInsets().getBottom();
      double scale = Math.min(1, Math.min(availableWidth / pictureWidth, availableHeight / pictureHeight));
      if (scale <= 0) {
         return;
      }
      double width = (sideways ? pictureHeight : pictureWidth) * scale;
      double height = (sideways ? pictureWidth : pictureHeight) * scale;
      view.setFitWidth(width);
      view.setFitHeight(height);
      // Rotation turns the view around its centre, so centring the unrotated box centres the picture.
      view.relocate((getWidth() - width) / 2, (getHeight() - height) / 2);
   }
}
