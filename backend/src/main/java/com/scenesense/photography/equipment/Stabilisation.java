package com.scenesense.photography.equipment;

/**
 * Whether a camera body or lens is stabilised. {@code ratedStops} is the manufacturer's rating
 * (CIPA), when known.
 */
public record Stabilisation(Presence presence, Double ratedStops) {

  public enum Presence {
    YES,
    NO,
    UNKNOWN
  }

  public static final Stabilisation NONE = new Stabilisation(Presence.NO, null);
  public static final Stabilisation UNKNOWN = new Stabilisation(Presence.UNKNOWN, null);

  public Stabilisation {
    if (presence == null) {
      throw new IllegalArgumentException("presence is required");
    }
    if (ratedStops != null && (presence != Presence.YES || ratedStops < 0 || ratedStops > 10)) {
      throw new IllegalArgumentException("ratedStops needs presence YES and 0–10 stops");
    }
  }

  public static Stabilisation rated(double stops) {
    return new Stabilisation(Presence.YES, stops);
  }

  public static Stabilisation unrated() {
    return new Stabilisation(Presence.YES, null);
  }
}
