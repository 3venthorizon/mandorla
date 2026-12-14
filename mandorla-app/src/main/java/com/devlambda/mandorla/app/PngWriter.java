package com.devlambda.mandorla.app;

import javafx.scene.image.Image;
import javafx.scene.image.PixelFormat;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.CRC32;
import java.util.zip.DeflaterOutputStream;

/// Writes a JavaFX image as an RGBA PNG without `javafx.swing` or `java.desktop`.
final class PngWriter {

   private static final byte[] SIGNATURE = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};

   private PngWriter() {
   }

   static void write(Image image, Path file) throws IOException {
      int width = (int) image.getWidth();
      int height = (int) image.getHeight();
      int[] argb = new int[width * height];
      image.getPixelReader().getPixels(0, 0, width, height, PixelFormat.getIntArgbInstance(), argb, 0, width);

      ByteArrayOutputStream raw = new ByteArrayOutputStream();
      try (DeflaterOutputStream deflate = new DeflaterOutputStream(raw)) {
         byte[] line = new byte[1 + width * 4];
         for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
               int p = argb[y * width + x];
               int i = 1 + x * 4;
               line[i] = (byte) (p >> 16);
               line[i + 1] = (byte) (p >> 8);
               line[i + 2] = (byte) p;
               line[i + 3] = (byte) (p >>> 24);
            }
            deflate.write(line);
         }
      }

      ByteArrayOutputStream header = new ByteArrayOutputStream();
      DataOutputStream ihdr = new DataOutputStream(header);
      ihdr.writeInt(width);
      ihdr.writeInt(height);
      ihdr.write(new byte[] {8, 6, 0, 0, 0});

      try (OutputStream out = Files.newOutputStream(file)) {
         out.write(SIGNATURE);
         chunk(out, "IHDR", header.toByteArray());
         chunk(out, "IDAT", raw.toByteArray());
         chunk(out, "IEND", new byte[0]);
      }
   }

   private static void chunk(OutputStream out, String type, byte[] data) throws IOException {
      DataOutputStream stream = new DataOutputStream(out);
      byte[] name = type.getBytes(StandardCharsets.US_ASCII);
      CRC32 crc = new CRC32();
      crc.update(name);
      crc.update(data);
      stream.writeInt(data.length);
      stream.write(name);
      stream.write(data);
      stream.writeInt((int) crc.getValue());
   }
}
