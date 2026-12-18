package com.scenesense.photography.catalogue;

import java.util.List;

/** The catalogue's versioned data files (PHASE-4-PLAN §3.1). */
public final class CatalogueFiles {

  private CatalogueFiles() {}

  /** Lists the files to load, as classpath resources, so tests can point at fixture data. */
  public record Index(
      int version, String mounts, String manufacturers, List<String> cameras, List<String> lenses) {
    public Index {
      Check.require(version >= 1, "index version must be at least 1");
      Check.require(Check.present(mounts), "index.mounts is required");
      Check.require(Check.present(manufacturers), "index.manufacturers is required");
      cameras = List.copyOf(cameras);
      lenses = List.copyOf(lenses);
    }
  }

  public record MountFile(int version, List<MountEntry> mounts) {
    public MountFile {
      Check.require(version >= 1, "version must be at least 1");
      mounts = List.copyOf(mounts);
    }
  }

  /** Manufacturer names for neutral terms (PHASE-4-PLAN §15). */
  public record ManufacturerFile(int version, List<ManufacturerNames> manufacturers) {
    public ManufacturerFile {
      Check.require(version >= 1, "version must be at least 1");
      manufacturers = List.copyOf(manufacturers);
    }
  }

  /** One manufacturer's bodies; each entry must be that manufacturer's. */
  public record CameraFile(int version, Manufacturer manufacturer, List<CameraEntry> cameras) {
    public CameraFile {
      Check.require(version >= 1, "version must be at least 1");
      Check.require(manufacturer != null, "manufacturer is required");
      cameras = List.copyOf(cameras);
      for (CameraEntry c : cameras) {
        Check.require(
            c.manufacturer() == manufacturer, c.id() + " is in the " + manufacturer + " file");
      }
    }
  }

  public record LensFile(int version, Manufacturer manufacturer, List<LensEntry> lenses) {
    public LensFile {
      Check.require(version >= 1, "version must be at least 1");
      Check.require(manufacturer != null, "manufacturer is required");
      lenses = List.copyOf(lenses);
      for (LensEntry l : lenses) {
        Check.require(
            l.manufacturer() == manufacturer, l.id() + " is in the " + manufacturer + " file");
      }
    }
  }
}
