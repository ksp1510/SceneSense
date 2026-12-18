package com.scenesense.photography.catalogue;

import com.scenesense.photography.equipment.SensorFormat;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

/**
 * The camera and lens catalogue (PHASE-4-PLAN §3, §4): validated as a whole at startup, read-only
 * afterwards. Pure domain code: whether unverified entries are offered is passed in by the caller.
 */
public final class Catalogue {

  private final int version;
  private final Map<String, MountEntry> mounts;
  private final Map<String, CameraEntry> cameras;
  private final Map<String, LensEntry> lenses;

  public Catalogue(List<MountEntry> mounts, List<CameraEntry> cameras, List<LensEntry> lenses) {
    this(1, mounts, cameras, lenses);
  }

  /**
   * @param version the index file's version, recorded with saved equipment (PHASE-4-PLAN §6.1)
   */
  public Catalogue(
      int version, List<MountEntry> mounts, List<CameraEntry> cameras, List<LensEntry> lenses) {
    this.version = version;
    this.mounts = index(mounts, MountEntry::id, "mount");
    this.cameras = index(cameras, CameraEntry::id, "camera");
    this.lenses = index(lenses, LensEntry::id, "lens");

    Set<String> builtInLenses = new HashSet<>();
    for (CameraEntry camera : this.cameras.values()) {
      String where = "camera " + camera.id() + ": ";
      var mount = camera.mount();
      if (mount.fixedLens()) {
        LensEntry lens = this.lenses.get(mount.builtInLensId());
        Check.require(lens != null, where + "unknown built-in lens " + mount.builtInLensId());
        Check.require(lens.fixed(), where + "its built-in lens must have mount FIXED");
        Check.require(
            lens.manufacturer() == camera.manufacturer(),
            where + "its built-in lens has another manufacturer");
        Check.require(
            builtInLenses.add(lens.id()), where + "another camera already has lens " + lens.id());
      } else {
        MountEntry m = this.mounts.get(mount.lensMount());
        Check.require(m != null, where + "unknown mount " + mount.lensMount());
        for (CameraEntry.AutoCrop crop : mount.autoCrop()) {
          Check.require(
              m.accepts().contains(crop.coverage()),
              where + "crop mode for a coverage its mount doesn't accept: " + crop.coverage());
          Check.require(
              !covers(crop.coverage(), camera.sensor().format()),
              where + "crop mode for a coverage that already covers its sensor");
        }
      }
    }
    for (LensEntry lens : this.lenses.values()) {
      String where = "lens " + lens.id() + ": ";
      if (lens.fixed()) {
        Check.require(
            builtInLenses.contains(lens.id()), where + "no camera has this built-in lens");
      } else {
        MountEntry m = this.mounts.get(lens.lensMount());
        Check.require(m != null, where + "unknown mount " + lens.lensMount());
        Check.require(
            m.accepts().contains(lens.coverage()),
            where + "mount " + m.id() + " doesn't accept coverage " + lens.coverage());
      }
    }
  }

  private static <T> Map<String, T> index(List<T> items, Function<T, String> id, String kind) {
    Check.require(items != null, kind + " list is required");
    Map<String, T> byId = new LinkedHashMap<>();
    for (T item : items) {
      Check.require(item != null, "empty " + kind + " entry");
      Check.require(
          byId.put(id.apply(item), item) == null, "duplicate " + kind + " id " + id.apply(item));
    }
    return byId;
  }

  /** True when a lens with this coverage fills a sensor of this format. */
  static boolean covers(SensorFormat coverage, SensorFormat sensor) {
    return coverage.cropFactor() <= sensor.cropFactor() + 1e-9;
  }

  // --- Lookups -----------------------------------------------------------------------------

  /** Bodies offered to users, by manufacturer then model. */
  public int version() {
    return version;
  }

  public List<CameraEntry> cameras(boolean showUnverified) {
    return cameras.values().stream()
        .filter(c -> offered(c, showUnverified))
        .sorted(Comparator.comparing(CameraEntry::manufacturer).thenComparing(CameraEntry::model))
        .toList();
  }

  /** Interchangeable lenses offered to users; built-in lenses only come with their camera. */
  public List<LensEntry> lenses(boolean showUnverified) {
    return lenses.values().stream()
        .filter(l -> !l.fixed() && offered(l, showUnverified))
        .sorted(Comparator.comparing(LensEntry::manufacturer).thenComparing(LensEntry::model))
        .toList();
  }

  /** A body by id: offered or retired, but an unverified one only where switched on. */
  public Optional<CameraEntry> camera(String id, boolean showUnverified) {
    return Optional.ofNullable(id == null ? null : cameras.get(id))
        .filter(c -> c.verification().visible(showUnverified));
  }

  public Optional<LensEntry> lens(String id, boolean showUnverified) {
    return Optional.ofNullable(id == null ? null : lenses.get(id))
        .filter(l -> l.verification().visible(showUnverified));
  }

  public Optional<MountEntry> mount(String id) {
    return Optional.ofNullable(id == null ? null : mounts.get(id));
  }

  /** Lenses offered with this body: its built-in lens, or those its mount takes natively. */
  public List<LensEntry> compatibleLenses(CameraEntry camera, boolean showUnverified) {
    if (camera.mount().fixedLens()) {
      LensEntry lens = lenses.get(camera.mount().builtInLensId());
      return lens.verification().offered(showUnverified) ? List.of(lens) : List.of();
    }
    return lenses(showUnverified).stream()
        .filter(l -> pairing(camera, l, showUnverified).isPresent())
        .toList();
  }

  private boolean offered(CameraEntry camera, boolean showUnverified) {
    if (!camera.verification().offered(showUnverified)) {
      return false;
    }
    var mount = camera.mount();
    return mount.fixedLens()
        ? lenses.get(mount.builtInLensId()).verification().offered(showUnverified)
        : mounts.get(mount.lensMount()).verification().offered(showUnverified);
  }

  private boolean offered(LensEntry lens, boolean showUnverified) {
    return lens.verification().offered(showUnverified)
        && (lens.fixed() || mounts.get(lens.lensMount()).verification().offered(showUnverified));
  }

  // --- Compatibility ------------------------------------------------------------------------

  /**
   * How this lens works on this body, or empty when it doesn't fit natively (§4.1, §4.2). Retired
   * entries still pair, so saved equipment keeps working.
   */
  public Optional<Pairing> pairing(CameraEntry camera, LensEntry lens, boolean showUnverified) {
    if (!camera.verification().visible(showUnverified)
        || !lens.verification().visible(showUnverified)) {
      return Optional.empty();
    }
    var mount = camera.mount();
    SensorFormat sensor = camera.sensor().format();
    if (mount.fixedLens()) {
      return lens.id().equals(mount.builtInLensId())
          ? Optional.of(
              new Pairing(camera, lens, null, sensor, camera.sensor().cropFactor(), false))
          : Optional.empty();
    }
    MountEntry m = mounts.get(mount.lensMount());
    if (lens.fixed()
        || !lens.lensMount().equals(m.id())
        || !m.accepts().contains(lens.coverage())
        || !m.verification().visible(showUnverified)) {
      return Optional.empty();
    }
    if (covers(lens.coverage(), sensor)) {
      return Optional.of(new Pairing(camera, lens, m, sensor, camera.sensor().cropFactor(), false));
    }
    return mount.autoCrop().stream()
        .filter(c -> c.coverage() == lens.coverage())
        .findFirst()
        .map(c -> new Pairing(camera, lens, m, c.coverage(), c.cropFactor(), true));
  }

  /**
   * A body and lens that fit together.
   *
   * @param mount null for a built-in lens
   * @param format the sensor format in use: the lens's coverage in crop mode
   * @param cropFactor the stated crop factor in use; null for the format's nominal one
   */
  public record Pairing(
      CameraEntry camera,
      LensEntry lens,
      MountEntry mount,
      SensorFormat format,
      Double cropFactor,
      boolean cropMode) {

    /** Verified only when the body, the lens and the mount the pairing relies on all are. */
    public boolean verified() {
      return camera.verification().verified()
          && lens.verification().verified()
          && (mount == null || mount.verification().verified());
    }
  }
}
