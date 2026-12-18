package com.scenesense.photography.catalogue;

import com.scenesense.photography.equipment.ExposureMode;
import com.scenesense.photography.equipment.FocusMode;
import com.scenesense.photography.equipment.MeteringMode;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * One manufacturer's own names for the engine's neutral terms (PHASE-4-PLAN §5, §15). Names are
 * labels shown beside the neutral term; the engine never reads them. Like a specification, each
 * name cites the manufacturer document it comes from, and the record is verified as a whole.
 *
 * @param bodies names that differ for particular bodies, per their own manuals
 */
public record ManufacturerNames(
    Manufacturer manufacturer,
    Names names,
    List<BodyName> bodies,
    Map<String, SourceRef> sources,
    Verification verification) {

  /** The settings that carry manufacturer names (N1). */
  public enum NamedSetting {
    SHOOTING_MODE,
    FOCUS_MODE,
    METERING
  }

  /** The manufacturer's usual names. A term left out has no name and shows neutrally. */
  public record Names(
      Map<ExposureMode, Name> exposureMode,
      Map<FocusMode, Name> focusMode,
      Map<MeteringMode, Name> metering) {
    public Names {
      exposureMode = exposureMode == null ? Map.of() : Map.copyOf(exposureMode);
      focusMode = focusMode == null ? Map.of() : Map.copyOf(focusMode);
      metering = metering == null ? Map.of() : Map.copyOf(metering);
    }

    Name get(NamedSetting setting, String term) {
      return switch (setting) {
        case SHOOTING_MODE -> exposureMode.get(ExposureMode.valueOf(term));
        case FOCUS_MODE -> focusMode.get(FocusMode.valueOf(term));
        case METERING -> metering.get(MeteringMode.valueOf(term));
      };
    }
  }

  public record Name(String name, String source) implements Cited {
    public Name {
      checkName(name);
    }
  }

  /**
   * @param cameras catalogue ids of this manufacturer's bodies whose manuals use this name
   * @param term the neutral term, e.g. CONTINUOUS
   */
  public record BodyName(
      List<String> cameras, NamedSetting setting, String term, String name, String source)
      implements Cited {
    public BodyName {
      Check.require(cameras != null && !cameras.isEmpty(), "a body name names its cameras");
      cameras = List.copyOf(cameras);
      Check.require(setting != null, "a body name names its setting");
      Check.require(known(setting, term), "unknown " + setting + " term " + term);
      checkName(name);
    }
  }

  public ManufacturerNames {
    Check.require(manufacturer != null, "names: manufacturer is required");
    String where = "names for " + manufacturer + ": ";
    Check.require(names != null, where + "names is required");
    bodies = bodies == null ? List.of() : List.copyOf(bodies);
    Check.require(verification != null, where + "verification is required");
    Set<String> overridden = new HashSet<>();
    for (BodyName o : bodies) {
      for (String camera : o.cameras()) {
        Check.require(
            overridden.add(camera + "/" + o.setting() + "/" + o.term()),
            where + "two body names for " + camera + " " + o.term());
      }
    }
    List<Cited> cited = new ArrayList<>();
    cited.addAll(names.exposureMode().values());
    cited.addAll(names.focusMode().values());
    cited.addAll(names.metering().values());
    cited.addAll(bodies);
    sources = Sources.check(where, sources, cited);
  }

  /** The name this body's manual uses for a neutral term, or null when there is none. */
  Name nameFor(String cameraId, NamedSetting setting, String term) {
    for (BodyName o : bodies) {
      if (o.setting() == setting && o.term().equals(term) && o.cameras().contains(cameraId)) {
        return new Name(o.name(), o.source());
      }
    }
    return names.get(setting, term);
  }

  static boolean known(NamedSetting setting, String term) {
    if (term == null) {
      return false;
    }
    try {
      switch (setting) {
        case SHOOTING_MODE -> ExposureMode.valueOf(term);
        case FOCUS_MODE -> FocusMode.valueOf(term);
        case METERING -> MeteringMode.valueOf(term);
      }
      return true;
    } catch (IllegalArgumentException e) {
      return false;
    }
  }

  private static void checkName(String name) {
    Check.require(Check.present(name), "a name can't be blank");
    Check.require(name.strip().length() <= 40, "a name is at most 40 characters: " + name);
  }
}
