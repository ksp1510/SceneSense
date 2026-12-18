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
 * @param ndFilterStops the neutral density filter, in whole stops, these settings assume; 0 for
 *     none. The shutter speed already allows for a filter stronger than strictly needed
 */
public record ExposureSolution(
    Stop aperture,
    Stop shutter,
    Stop iso,
    boolean tripodRequired,
    boolean isoAboveIntentCeiling,
    boolean apertureOpenedForShutter,
    boolean floorUnreachable,
    int exposureShortfallThirds,
    int ndFilterStops) {}
