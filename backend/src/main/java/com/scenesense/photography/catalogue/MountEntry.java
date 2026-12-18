package com.scenesense.photography.catalogue;

import com.scenesense.photography.equipment.SensorFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A lens mount and the lens coverages it accepts natively (PHASE-4-PLAN §4.1). Adapters are out of
 * scope (D7). The mount's facts need a source like any specification.
 *
 * @param id e.g. CANON_RF
 * @param accepts lens coverages the mount takes, e.g. full-frame and APS-C lenses
 */
public record MountEntry(
    String id,
    String name,
    Manufacturer manufacturer,
    Set<SensorFormat> accepts,
    String source,
    Map<String, SourceRef> sources,
    Verification verification)
    implements Cited {

  public MountEntry {
    Check.require(id != null && id.matches("[A-Z0-9_]{2,40}"), "mount id is invalid: " + id);
    Check.require(!LensEntry.FIXED_MOUNT.equals(id), "FIXED is reserved for built-in lenses");
    String where = "mount " + id + ": ";
    Check.require(Check.present(name), where + "name is required");
    Check.require(manufacturer != null, where + "manufacturer is required");
    Check.require(accepts != null && !accepts.isEmpty(), where + "accepts is required");
    accepts = Set.copyOf(accepts);
    Check.require(verification != null, where + "verification is required");
    sources = Sources.check(where, sources, List.of((Cited) () -> source));
  }
}
