package com.scenesense.analysis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.scenesense.common.error.ApiException;
import com.scenesense.common.error.ErrorCode;
import com.scenesense.security.RateLimitPolicy;
import java.time.Duration;
import java.util.Arrays;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.util.unit.DataSize;

class ImageValidatorTest {

  private final ImageValidator validator =
      new ImageValidator(
          new SceneAnalysisProperties(
              DataSize.ofMegabytes(2),
              2048,
              256,
              500,
              new RateLimitPolicy(30, Duration.ofHours(1)),
              DataSize.ofKilobytes(40),
              320));

  private static MockMultipartFile file(byte[] bytes, String contentType) {
    return new MockMultipartFile("image", "frame.jpg", contentType, bytes);
  }

  private static ErrorCode codeOf(Runnable action) {
    try {
      action.run();
    } catch (ApiException e) {
      return e.code();
    }
    throw new AssertionError("Expected an ApiException");
  }

  @Test
  void acceptsAJpegAndReportsItsDimensions() {
    byte[] bytes = TestImages.jpeg(640, 480);
    var image = validator.validate(file(bytes, "image/jpeg"));
    assertThat(image.mimeType()).isEqualTo("image/jpeg");
    assertThat(image.width()).isEqualTo(640);
    assertThat(image.height()).isEqualTo(480);
    assertThat(image.bytes()).isEqualTo(bytes);
  }

  @Test
  void acceptsImagesAtTheDimensionLimits() {
    var image = validator.validate(file(TestImages.jpeg(2048, 256), "image/jpeg"));
    assertThat(image.width()).isEqualTo(2048);
  }

  @Test
  void ignoresTheDeclaredContentType() {
    // Sniffed from the bytes: a JPEG declared as octet-stream is still a JPEG...
    assertThat(validator.validate(file(TestImages.jpeg(400, 300), "application/octet-stream")))
        .isNotNull();
    // ...and a PNG declared as JPEG is still refused.
    assertThat(codeOf(() -> validator.validate(file(TestImages.png(400, 300), "image/jpeg"))))
        .isEqualTo(ErrorCode.UNSUPPORTED_MEDIA_TYPE);
  }

  @Test
  void requiresAnImage() {
    assertThat(codeOf(() -> validator.validate((MockMultipartFile) null)))
        .isEqualTo(ErrorCode.VALIDATION_FAILED);
    assertThat(codeOf(() -> validator.validate(file(new byte[0], "image/jpeg"))))
        .isEqualTo(ErrorCode.VALIDATION_FAILED);
  }

  @Test
  void rejectsFilesOverTheSizeLimit() {
    byte[] big = new byte[(int) DataSize.ofMegabytes(2).toBytes() + 1];
    big[0] = (byte) 0xFF;
    big[1] = (byte) 0xD8;
    big[2] = (byte) 0xFF;
    assertThat(codeOf(() -> validator.validate(file(big, "image/jpeg"))))
        .isEqualTo(ErrorCode.PAYLOAD_TOO_LARGE);
  }

  @Test
  void rejectsImagesThatAreTooLargeOrTooSmall() {
    assertThatThrownBy(() -> validator.validate(file(TestImages.jpeg(2049, 300), "image/jpeg")))
        .isInstanceOfSatisfying(
            ApiException.class,
            e -> {
              assertThat(e.code()).isEqualTo(ErrorCode.VALIDATION_FAILED);
              assertThat(e.details().getFirst().message()).contains("2048");
            });
    assertThatThrownBy(() -> validator.validate(file(TestImages.jpeg(300, 255), "image/jpeg")))
        .isInstanceOfSatisfying(
            ApiException.class, e -> assertThat(e.details().getFirst().message()).contains("256"));
  }

  @Test
  void rejectsGarbageWithAJpegSignature() {
    byte[] garbage = new byte[1000];
    Arrays.fill(garbage, (byte) 0x42);
    garbage[0] = (byte) 0xFF;
    garbage[1] = (byte) 0xD8;
    garbage[2] = (byte) 0xFF;
    assertThat(codeOf(() -> validator.validate(file(garbage, "image/jpeg"))))
        .isEqualTo(ErrorCode.VALIDATION_FAILED);
  }

  @Test
  void rejectsATruncatedJpeg() {
    byte[] whole = TestImages.jpeg(800, 600);
    byte[] truncated = Arrays.copyOf(whole, whole.length / 2);
    assertThat(codeOf(() -> validator.validate(file(truncated, "image/jpeg"))))
        .isEqualTo(ErrorCode.VALIDATION_FAILED);
  }
}
