import module java.base;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.geom.Area;
import java.awt.geom.Ellipse2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.imageio.ImageIO;

/// Draws the app icon: the two rings of the logo with the mandorla between them filled. To be run from the project
/// folder after changing the design: `java packaging/DrawIcon.java`. Its results are kept in Git.
final class DrawIcon {

   private static final int[] SIZES = {16, 20, 24, 32, 48, 64, 128, 256};
   private static final int[] WINDOW_SIZES = {16, 32, 48, 256};

   void main() throws IOException {
      Map<Integer, byte[]> images = new LinkedHashMap<>();
      for (int size : SIZES) {
         images.put(size, png(size));
      }
      Files.write(Path.of("packaging/mandorla.ico"), ico(images));
      Path folder = Files.createDirectories(
            Path.of("mandorla-app/src/main/resources/com/devlambda/mandorla/app/icon"));
      for (int size : WINDOW_SIZES) {
         Files.write(folder.resolve(size + ".png"), images.get(size));
      }
   }

   private static byte[] png(int size) throws IOException {
      BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
      Graphics2D g = image.createGraphics();
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
      g.transform(AffineTransform.getScaleInstance(size / 64.0, size / 64.0));
      g.setColor(new Color(0x2F6FED));
      g.fill(new RoundRectangle2D.Double(0, 0, 64, 64, 28, 28));
      Ellipse2D left = new Ellipse2D.Double(8, 17, 30, 30);
      Ellipse2D right = new Ellipse2D.Double(26, 17, 30, 30);
      Area mandorla = new Area(left);
      mandorla.intersect(new Area(right));
      g.setColor(Color.WHITE);
      g.fill(mandorla);
      // Thinner lines would vanish at the smallest sizes.
      g.setStroke(new BasicStroke(size <= 24 ? 5.5f : 4));
      g.draw(left);
      g.draw(right);
      g.dispose();
      ByteArrayOutputStream out = new ByteArrayOutputStream();
      ImageIO.write(image, "png", out);
      return out.toByteArray();
   }

   /// A directory of 16 bytes for each image, followed by the images.
   private static byte[] ico(Map<Integer, byte[]> images) {
      int offset = 6 + 16 * images.size();
      int length = images.values().stream()
            .mapToInt(i -> i.length)
            .sum();
      ByteBuffer ico = ByteBuffer.allocate(offset + length).order(ByteOrder.LITTLE_ENDIAN);
      ico.putShort((short) 0).putShort((short) 1).putShort((short) images.size());
      for (Map.Entry<Integer, byte[]> image : images.entrySet()) {
         byte side = (byte) (image.getKey() % 256);
         ico.put(side).put(side).putShort((short) 0).putShort((short) 1).putShort((short) 32)
               .putInt(image.getValue().length).putInt(offset);
         offset += image.getValue().length;
      }
      images.values().forEach(ico::put);
      return ico.array();
   }
}
