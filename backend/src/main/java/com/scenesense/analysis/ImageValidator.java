package com.scenesense.analysis;

import com.scenesense.analysis.SceneAnalysisProvider.SceneImage;
import com.scenesense.common.error.ApiException;
import com.scenesense.common.error.ErrorCode;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Iterator;
import java.util.List;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.MemoryCacheImageInputStream;
import org.springframework.stereotype.Component;
import org.springframework.util.unit.DataSize;
import org.springframework.web.multipart.MultipartFile;

/**
 * Rejects an upload before any AI request is made (TDD §5, step 3). The format is sniffed from the
 * bytes; the declared content type and file name are ignored. Dimensions are read from the header
 * and checked before the pixels are decoded, so an oversized image can't exhaust memory, and the
 * image is then fully decoded so truncated or malformed files are refused (decoder warnings, such
 * as a premature end of data, count as failures).
 *
 * <p>Only JPEG is accepted: the web app always sends JPEG (ADR-0006).
 */
@Component
public class ImageValidator {

  static final String JPEG = "image/jpeg";

  private final SceneAnalysisProperties properties;

  public ImageValidator(SceneAnalysisProperties properties) {
    this.properties = properties;
  }

  /** Limits for one kind of upload: the captured frame or its optional thumbnail. */
  private record Limits(String field, DataSize maxSize, int maxLongEdge, int minShortEdge) {}

  private Limits frame() {
    return new Limits(
        "image", properties.maxImageSize(), properties.maxLongEdge(), properties.minShortEdge());
  }

  private Limits thumbnail() {
    return new Limits(
        "thumbnail", properties.thumbnailMaxSize(), properties.thumbnailMaxLongEdge(), 16);
  }

  public SceneImage validate(MultipartFile file) {
    return validate(file, frame());
  }

  /** The thumbnail kept with the user's consent (PHASE-7-PLAN H4), checked like the frame. */
  public SceneImage validateThumbnail(MultipartFile file) {
    return validate(file, thumbnail());
  }

  private SceneImage validate(MultipartFile file, Limits limits) {
    if (file == null || file.isEmpty()) {
      throw ApiException.validation(limits.field(), "An image is required.");
    }
    if (file.getSize() > limits.maxSize().toBytes()) {
      throw tooLarge(limits);
    }
    byte[] bytes;
    try {
      bytes = file.getBytes();
    } catch (IOException e) {
      throw ApiException.validation(limits.field(), "The image could not be read.");
    }
    return validate(bytes, limits);
  }

  SceneImage validate(byte[] bytes) {
    return validate(bytes, frame());
  }

  private SceneImage validate(byte[] bytes, Limits limits) {
    if (bytes.length > limits.maxSize().toBytes()) {
      throw tooLarge(limits);
    }
    if (!isJpeg(bytes)) {
      throw new ApiException(ErrorCode.UNSUPPORTED_MEDIA_TYPE, "Only JPEG images are accepted.");
    }

    Iterator<ImageReader> readers = ImageIO.getImageReadersByFormatName("jpeg");
    if (!readers.hasNext()) {
      throw new IllegalStateException("No JPEG decoder available");
    }
    ImageReader reader = readers.next();
    try (ImageInputStream in = new MemoryCacheImageInputStream(new ByteArrayInputStream(bytes))) {
      reader.setInput(in, true, true);
      int width = reader.getWidth(0);
      int height = reader.getHeight(0);
      checkDimensions(width, height, limits);
      // The JDK decoder reports a truncated or corrupt stream as a warning and returns a partly
      // grey image; treat any warning as a failed decode.
      reader.addIIOReadWarningListener((source, warning) -> {
        throw new IllegalArgumentException("Corrupt JPEG: " + warning);
      });
      reader.read(0);
      return new SceneImage(bytes, JPEG, width, height);
    } catch (IOException | RuntimeException e) {
      if (e instanceof ApiException apiException) {
        throw apiException;
      }
      throw ApiException.validation(limits.field(), "The image could not be decoded.");
    } finally {
      reader.dispose();
    }
  }

  private static void checkDimensions(int width, int height, Limits limits) {
    int longEdge = Math.max(width, height);
    int shortEdge = Math.min(width, height);
    if (longEdge > limits.maxLongEdge()) {
      throw ApiException.validation(
          limits.field(),
          "The image is too large: at most %d pixels on the longest side."
              .formatted(limits.maxLongEdge()));
    }
    if (shortEdge < limits.minShortEdge()) {
      throw ApiException.validation(
          limits.field(),
          "The image is too small: at least %d pixels on the shortest side."
              .formatted(limits.minShortEdge()));
    }
  }

  private static ApiException tooLarge(Limits limits) {
    return new ApiException(
        ErrorCode.PAYLOAD_TOO_LARGE,
        "The image exceeds %s.".formatted(limits.maxSize()),
        List.of(),
        null);
  }

  /** JPEG files start with the SOI marker followed by another marker: FF D8 FF. */
  private static boolean isJpeg(byte[] bytes) {
    return bytes.length > 3
        && (bytes[0] & 0xFF) == 0xFF
        && (bytes[1] & 0xFF) == 0xD8
        && (bytes[2] & 0xFF) == 0xFF;
  }
}
