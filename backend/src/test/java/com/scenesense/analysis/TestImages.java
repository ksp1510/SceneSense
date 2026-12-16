package com.scenesense.analysis;

import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import javax.imageio.ImageIO;

/** Generates small images in memory for upload tests. */
public final class TestImages {

  private TestImages() {}

  public static byte[] jpeg(int width, int height) {
    return encode(width, height, "jpg");
  }

  public static byte[] png(int width, int height) {
    return encode(width, height, "png");
  }

  private static byte[] encode(int width, int height, String format) {
    BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
    Graphics2D g = image.createGraphics();
    // A gradient, so the JPEG has real entropy-coded data to truncate.
    g.setPaint(new GradientPaint(0, 0, Color.BLUE, width, height, Color.ORANGE));
    g.fillRect(0, 0, width, height);
    g.dispose();
    try (var out = new ByteArrayOutputStream()) {
      if (!ImageIO.write(image, format, out)) {
        throw new IllegalStateException("No writer for " + format);
      }
      return out.toByteArray();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
