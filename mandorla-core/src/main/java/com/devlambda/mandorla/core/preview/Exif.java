package com.devlambda.mandorla.core.preview;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/// Cameras store photos as the sensor saw them and note separately how the camera was held.
final class Exif {

   private static final int APP1 = 0xFFE1;
   private static final int START_OF_SCAN = 0xFFDA;
   private static final int EXIF = 0x45786966;
   private static final int LITTLE_ENDIAN = 0x4949;
   private static final int ORIENTATION = 0x0112;
   private static final int ENTRY_SIZE = 12;

   private Exif() {
   }

   /// How many degrees to turn the JPEG clockwise; 0 if it does not say, or is no JPEG.
   static int rotation(byte[] data) {
      try {
         return rotation(ByteBuffer.wrap(data));
      } catch (IndexOutOfBoundsException | IllegalArgumentException damaged) {
         return 0;
      }
   }

   private static int rotation(ByteBuffer jpeg) {
      if (jpeg.getShort(0) != (short) 0xFFD8) {
         return 0;
      }
      int segment = 2;
      int marker = jpeg.getShort(segment) & 0xFFFF;
      while (marker > 0xFF00 && marker != START_OF_SCAN) {
         if (marker == APP1 && jpeg.getInt(segment + 4) == EXIF) {
            return degrees(orientation(jpeg.slice(segment + 10, jpeg.limit() - segment - 10)));
         }
         segment += 2 + (jpeg.getShort(segment + 2) & 0xFFFF);
         marker = jpeg.getShort(segment) & 0xFFFF;
      }
      return 0;
   }

   private static int orientation(ByteBuffer tiff) {
      tiff.order(tiff.getShort(0) == LITTLE_ENDIAN ? ByteOrder.LITTLE_ENDIAN : ByteOrder.BIG_ENDIAN);
      int directory = tiff.getInt(4);
      int entries = tiff.getShort(directory) & 0xFFFF;
      for (int i = 0; i < entries; i++) {
         int entry = directory + 2 + i * ENTRY_SIZE;
         if (tiff.getShort(entry) == ORIENTATION) {
            return tiff.getShort(entry + 8);
         }
      }
      return 1;
   }

   private static int degrees(int orientation) {
      return switch (orientation) {
         case 3 -> 180;
         case 6 -> 90;
         case 8 -> 270;
         default -> 0;
      };
   }
}
