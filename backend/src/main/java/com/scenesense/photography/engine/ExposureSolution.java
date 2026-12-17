package com.scenesense.photography.engine;

import com.scenesense.photography.exposure.Stop;

/**
 * Exact settings solved from a meter reading. Aperture, shutter and ISO always give the metered
 * exposure value, except when {@link #exposureShortfallThirds} is non-zero because the equipment
 * can't reach it.
 *
 * @param tripodRequired the shutter is slower than the hand-holding limit; a tripod is needed
 * @param isoAboveIntentCeiling ISO was raised past the intent's ceiling to stop subject motion
 * @param floorUnreachable even at maximum ISO and aperture, the shutter is slower than motion needs
 * @param exposureShortfallThirds positive: too bright for the equipment (ND filter needed);
 *     negative: too dark (beyond the slowest shutter speed)
 */
public record ExposureSolution(
    Stop aperture,
    Stop shutter,
    Stop iso,
    boolean tripodRequired,
    boolean isoAboveIntentCeiling,
    boolean apertureOpenedForShutter,
    boolean floorUnreachable,
    int exposureShortfallThirds) {}
