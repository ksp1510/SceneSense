package com.scenesense.photography.engine;

import com.scenesense.photography.exposure.Stop;
import com.scenesense.photography.intent.Priorities;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Scores equivalent exposures (TDD §6.5): Score = Σ wᵢ·componentᵢ / Σ wᵢ over the four priorities
 * that bear on an exposure. Natural colour depends on white balance, not on the exposure, so it
 * isn't part of the score (PHASE-5-PLAN P13). Combinations outside the equipment's limits are
 * rejected before scoring.
 */
final class Ranking {

  /** One way to reach the metered exposure. */
  record Candidate(Stop aperture, Stop shutter, Stop iso, double score) {
    String display() {
      return aperture.display() + " · " + shutter.display() + " · " + iso.display();
    }
  }

  private Ranking() {}

  /**
   * @param floor the shutter speed below which the photograph blurs; null when nothing limits it
   *     (on a tripod with a still subject)
   */
  static List<Candidate> rank(
      int ev100Thirds, Priorities weights, Stop floor, ExposurePlan plan, ResolvedEquipment gear) {
    List<Candidate> candidates = new ArrayList<>();
    for (int a = gear.maximumAperture().index(); a <= gear.minimumAperture().index(); a++) {
      for (int i = gear.baseIso().index(); i <= gear.maximumIso().index(); i++) {
        int t = ev100Thirds + i - a;
        if (t < gear.slowestShutter().index() || t > gear.fastestShutter().index()) {
          continue; // invalid for this camera: rejected before ranking
        }
        Stop aperture = Stop.aperture(a);
        Stop shutter = Stop.shutter(t);
        Stop iso = Stop.iso(i);
        candidates.add(
            new Candidate(
                aperture, shutter, iso, score(aperture, shutter, iso, weights, floor, plan, gear)));
      }
    }
    candidates.sort(Comparator.comparingDouble(Candidate::score).reversed());
    return candidates;
  }

  static double score(
      Stop aperture,
      Stop shutter,
      Stop iso,
      Priorities w,
      Stop floor,
      ExposurePlan plan,
      ResolvedEquipment gear) {
    double isoStops = (iso.index() - gear.baseIso().index()) / 3.0;

    // Subject sharpness: full marks at or above the floor, falling to 0 two stops below it.
    double margin = floor == null ? 0 : (shutter.index() - floor.index()) / 3.0;
    double sharpness = margin >= 0 ? 1 : Math.max(0, 1 + margin / 2);

    // Depth of field: distance from the scene's depth target; also penalise going past the
    // diffraction cap, which costs detail.
    double depthMiss = Math.abs(aperture.index() - plan.depthTarget().index()) / 3.0;
    double pastCap = Math.max(0, aperture.index() - gear.diffractionCap().index()) / 3.0;
    double depth = Math.max(0, 1 - depthMiss / 3 - pastCap / 2);

    // Noise: falls to 0 six stops above base ISO.
    double noise = Math.max(0, 1 - isoStops / 6);

    // Exposure preservation: dynamic range shrinks as ISO rises (about a stop per stop of ISO);
    // falls to 0 four stops above base.
    double range = Math.max(0, 1 - isoStops / 4);

    double total =
        w.subjectSharpness() + w.depthOfField() + w.noiseControl() + w.exposurePreservation();
    return (w.subjectSharpness() * sharpness
            + w.depthOfField() * depth
            + w.noiseControl() * noise
            + w.exposurePreservation() * range)
        / total;
  }
}
