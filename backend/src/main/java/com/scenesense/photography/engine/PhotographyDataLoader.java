package com.scenesense.photography.engine;

import com.scenesense.photography.catalogue.CameraEntry;
import com.scenesense.photography.catalogue.Catalogue;
import com.scenesense.photography.catalogue.CatalogueFiles;
import com.scenesense.photography.catalogue.LensEntry;
import com.scenesense.photography.catalogue.ManufacturerNames;
import com.scenesense.photography.catalogue.MountEntry;
import com.scenesense.photography.equipment.GenericEquipment;
import com.scenesense.photography.intent.CreativeIntent;
import com.scenesense.photography.intent.IntentCatalog;
import com.scenesense.photography.intent.IntentProfile;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * Loads the versioned intent, heuristics and generic equipment files from the classpath. Strict: an
 * unknown field, a missing field or an invalid value fails loading, so a bad data file stops the
 * application at startup instead of producing odd recommendations.
 */
public final class PhotographyDataLoader {

  public static final String HEURISTICS_RESOURCE = "photography/heuristics.v1.json";

  public static final String GENERIC_EQUIPMENT_RESOURCE = "photography/equipment/generic.v1.json";

  /** The configured intents. Others in {@link CreativeIntent} are refused until a file is added. */
  public static final List<String> INTENT_RESOURCES =
      List.of(
          "photography/intents/balanced.v1.json",
          "photography/intents/maximum-sharpness.v1.json",
          "photography/intents/natural-landscape.v1.json",
          "photography/intents/portrait.v1.json",
          "photography/intents/low-light.v1.json",
          "photography/intents/bokeh.v1.json",
          "photography/intents/freeze-motion.v1.json",
          "photography/intents/wildlife.v1.json",
          "photography/intents/motion-blur.v1.json");

  private final JsonMapper mapper;

  public PhotographyDataLoader(JsonMapper mapper) {
    this.mapper =
        mapper
            .rebuild()
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .enable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES)
            .enable(DeserializationFeature.FAIL_ON_MISSING_CREATOR_PROPERTIES)
            .build();
  }

  public PhotographyHeuristics heuristics() {
    return read(HEURISTICS_RESOURCE, PhotographyHeuristics.class);
  }

  public GenericEquipment genericEquipment() {
    return read(GENERIC_EQUIPMENT_RESOURCE, GenericEquipment.class);
  }

  public IntentCatalog intents() {
    return intents(INTENT_RESOURCES);
  }

  /** The default catalogue index; tests and local setups can point at another. */
  public static final String CATALOGUE_INDEX_RESOURCE = "photography/catalogue/index.v1.json";

  /**
   * The camera and lens catalogue listed by {@code indexResource}, validated as a whole
   * (PHASE-4-PLAN §3.4).
   */
  public Catalogue catalogue(String indexResource) {
    CatalogueFiles.Index index = read(indexResource, CatalogueFiles.Index.class);
    List<MountEntry> mounts = read(index.mounts(), CatalogueFiles.MountFile.class).mounts();
    List<CameraEntry> cameras = new ArrayList<>();
    for (String resource : index.cameras()) {
      cameras.addAll(read(resource, CatalogueFiles.CameraFile.class).cameras());
    }
    List<LensEntry> lenses = new ArrayList<>();
    for (String resource : index.lenses()) {
      lenses.addAll(read(resource, CatalogueFiles.LensFile.class).lenses());
    }
    List<ManufacturerNames> names =
        read(index.manufacturers(), CatalogueFiles.ManufacturerFile.class).manufacturers();
    try {
      return new Catalogue(index.version(), mounts, cameras, lenses, names);
    } catch (IllegalArgumentException e) {
      throw new IllegalStateException(
          "Invalid catalogue " + indexResource + ": " + e.getMessage(), e);
    }
  }

  IntentCatalog intents(List<String> resources) {
    List<IntentProfile> profiles = new ArrayList<>();
    for (String resource : resources) {
      profiles.add(read(resource, IntentProfile.class));
    }
    return new IntentCatalog(profiles);
  }

  <T> T read(String resource, Class<T> type) {
    try (InputStream in =
        PhotographyDataLoader.class.getClassLoader().getResourceAsStream(resource)) {
      if (in == null) {
        throw new IllegalStateException("Missing photography data file: " + resource);
      }
      return mapper.readValue(in, type);
    } catch (JacksonException e) {
      throw new IllegalStateException(
          "Invalid photography data file " + resource + ": " + e.getOriginalMessage(), e);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
