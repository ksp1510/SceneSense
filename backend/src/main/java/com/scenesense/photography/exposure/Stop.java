package com.scenesense.photography.exposure;

import java.util.List;

/**
 * A nominal camera setting on the standard third-stop scale, identified by its index in thirds of a
 * stop. Larger indices always mean less light: a narrower aperture, a faster shutter speed. For
 * ISO, a larger index means more sensitivity.
 *
 * <ul>
 *   <li>Aperture: index = 6·log₂N, so f/1.0 is 0 and f/8 is 18.
 *   <li>Shutter: index = −3·log₂t, so 1 s is 0 and 1/125 s (exactly 1/128) is 21.
 *   <li>ISO: index = 3·log₂(ISO/100), so ISO 100 is 0 and ISO 400 is 6.
 * </ul>
 *
 * Labels are the values cameras display; {@link #exact()} is the true value behind each label.
 */
public record Stop(Kind kind, int index) implements Comparable<Stop> {

  public enum Kind {
    APERTURE,
    SHUTTER,
    ISO
  }

  /** f/0.8 to f/45. */
  private static final int APERTURE_FIRST = -2;

  private static final List<String> APERTURE_LABELS =
      List.of(
          "0.8", "0.9", "1.0", "1.1", "1.2", "1.4", "1.6", "1.8", "2", "2.2", "2.5", "2.8", "3.2",
          "3.5", "4", "4.5", "5", "5.6", "6.3", "7.1", "8", "9", "10", "11", "13", "14", "16", "18",
          "20", "22", "25", "29", "32", "36", "40", "45");

  /** 30 s (exactly 32 s) to 1/16000 s. */
  private static final int SHUTTER_FIRST = -15;

  private static final List<String> SHUTTER_LABELS =
      List.of(
          "30\"", "25\"", "20\"", "15\"", "13\"", "10\"", "8\"", "6\"", "5\"", "4\"", "3.2\"",
          "2.5\"", "2\"", "1.6\"", "1.3\"", "1\"", "0.8\"", "0.6\"", "0.5\"", "0.4\"", "0.3\"",
          "1/4", "1/5", "1/6", "1/8", "1/10", "1/13", "1/15", "1/20", "1/25", "1/30", "1/40",
          "1/50", "1/60", "1/80", "1/100", "1/125", "1/160", "1/200", "1/250", "1/320", "1/400",
          "1/500", "1/640", "1/800", "1/1000", "1/1250", "1/1600", "1/2000", "1/2500", "1/3200",
          "1/4000", "1/5000", "1/6400", "1/8000", "1/10000", "1/12800", "1/16000");

  /** ISO 25 to ISO 409600. */
  private static final int ISO_FIRST = -6;

  private static final List<String> ISO_LABELS =
      List.of(
          "25", "32", "40", "50", "64", "80", "100", "125", "160", "200", "250", "320", "400",
          "500", "640", "800", "1000", "1250", "1600", "2000", "2500", "3200", "4000", "5000",
          "6400", "8000", "10000", "12800", "16000", "20000", "25600", "32000", "40000", "51200",
          "64000", "80000", "102400", "128000", "160000", "204800", "256000", "320000", "409600");

  /** Within this many thirds of a nominal value, an exact value rounds to it. */
  private static final double TOLERANCE = 0.05;

  public Stop {
    if (index < first(kind) || index > last(kind)) {
      throw new IllegalArgumentException(
          "%s index %d is outside the supported scale".formatted(kind, index));
    }
  }

  public static Stop aperture(int index) {
    return new Stop(Kind.APERTURE, index);
  }

  public static Stop shutter(int index) {
    return new Stop(Kind.SHUTTER, index);
  }

  public static Stop iso(int index) {
    return new Stop(Kind.ISO, index);
  }

  /** The nominal f-number nearest to {@code fNumber}, e.g. 5.6 → f/5.6. */
  public static Stop nearestAperture(double fNumber) {
    return new Stop(
        Kind.APERTURE, clamp(Kind.APERTURE, Math.round(rawIndex(Kind.APERTURE, fNumber))));
  }

  /** The nominal shutter speed nearest to {@code seconds}, e.g. 1/125 → 1/125. */
  public static Stop nearestShutter(double seconds) {
    return new Stop(Kind.SHUTTER, clamp(Kind.SHUTTER, Math.round(rawIndex(Kind.SHUTTER, seconds))));
  }

  /** The nominal ISO nearest to {@code iso}. */
  public static Stop nearestIso(double iso) {
    return new Stop(Kind.ISO, clamp(Kind.ISO, Math.round(rawIndex(Kind.ISO, iso))));
  }

  /** The slowest nominal shutter speed that is at least as fast as {@code seconds}. */
  public static Stop shutterAtLeastAsFastAs(double seconds) {
    double raw = rawIndex(Kind.SHUTTER, seconds);
    return new Stop(Kind.SHUTTER, clamp(Kind.SHUTTER, (long) Math.ceil(raw - TOLERANCE)));
  }

  /** The narrowest nominal aperture that is no narrower than {@code fNumber}. */
  public static Stop apertureNoNarrowerThan(double fNumber) {
    double raw = rawIndex(Kind.APERTURE, fNumber);
    return new Stop(Kind.APERTURE, clamp(Kind.APERTURE, (long) Math.floor(raw + TOLERANCE)));
  }

  /** The widest nominal aperture that is no wider than {@code fNumber}. */
  public static Stop apertureNoWiderThan(double fNumber) {
    double raw = rawIndex(Kind.APERTURE, fNumber);
    return new Stop(Kind.APERTURE, clamp(Kind.APERTURE, (long) Math.ceil(raw - TOLERANCE)));
  }

  /** The exact value: f-number, seconds or ISO. */
  public double exact() {
    return switch (kind) {
      case APERTURE -> Math.pow(2, index / 6.0);
      case SHUTTER -> Math.pow(2, -index / 3.0);
      case ISO -> 100 * Math.pow(2, index / 3.0);
    };
  }

  /** The value as cameras show it, without a unit: "5.6", "1/125", "30\"", "400". */
  public String label() {
    return switch (kind) {
      case APERTURE -> APERTURE_LABELS.get(index - APERTURE_FIRST);
      case SHUTTER -> SHUTTER_LABELS.get(index - SHUTTER_FIRST);
      case ISO -> ISO_LABELS.get(index - ISO_FIRST);
    };
  }

  /** The label with its unit: "f/5.6", "1/125 s", "30 s", "ISO 400". */
  public String display() {
    return switch (kind) {
      case APERTURE -> "f/" + label();
      case SHUTTER -> label().endsWith("\"") ? label().replace("\"", " s") : label() + " s";
      case ISO -> "ISO " + label();
    };
  }

  /** This setting moved by {@code thirds}, clamped to the scale. */
  public Stop plus(int thirds) {
    return new Stop(kind, clamp(kind, (long) index + thirds));
  }

  public boolean canMove(int thirds) {
    long next = (long) index + thirds;
    return next >= first(kind) && next <= last(kind);
  }

  @Override
  public int compareTo(Stop other) {
    if (other.kind != kind) {
      throw new IllegalArgumentException("Can't compare " + kind + " with " + other.kind);
    }
    return Integer.compare(index, other.index);
  }

  @Override
  public String toString() {
    return display();
  }

  private static double rawIndex(Kind kind, double value) {
    if (!(value > 0) || Double.isInfinite(value)) {
      throw new IllegalArgumentException(kind + " value must be a positive number");
    }
    return switch (kind) {
      case APERTURE -> 6 * ExposureMath.log2(value);
      case SHUTTER -> -3 * ExposureMath.log2(value);
      case ISO -> 3 * ExposureMath.log2(value / 100.0);
    };
  }

  private static int first(Kind kind) {
    return switch (kind) {
      case APERTURE -> APERTURE_FIRST;
      case SHUTTER -> SHUTTER_FIRST;
      case ISO -> ISO_FIRST;
    };
  }

  private static int last(Kind kind) {
    return switch (kind) {
      case APERTURE -> APERTURE_FIRST + APERTURE_LABELS.size() - 1;
      case SHUTTER -> SHUTTER_FIRST + SHUTTER_LABELS.size() - 1;
      case ISO -> ISO_FIRST + ISO_LABELS.size() - 1;
    };
  }

  private static int clamp(Kind kind, long index) {
    return (int) Math.max(first(kind), Math.min(last(kind), index));
  }
}
