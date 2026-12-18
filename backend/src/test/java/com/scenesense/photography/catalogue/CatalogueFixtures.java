package com.scenesense.photography.catalogue;

import com.scenesense.photography.PhotographyFixtures;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.function.Consumer;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * The example catalogue in {@code photography/catalogue-fixture/}: test data with example.com
 * sources, not real products.
 */
final class CatalogueFixtures {

  static final String INDEX = "photography/catalogue-fixture/index.v1.json";
  private static final String DIR = "photography/catalogue-fixture/";

  /** The same strictness as {@code PhotographyDataLoader}. */
  static final JsonMapper STRICT =
      JsonMapper.builder()
          .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
          .enable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES)
          .enable(DeserializationFeature.FAIL_ON_MISSING_CREATOR_PROPERTIES)
          .build();

  private CatalogueFixtures() {}

  static Catalogue catalogue() {
    return PhotographyFixtures.loader().catalogue(INDEX);
  }

  static ObjectNode json(String file) {
    try (InputStream in =
        CatalogueFixtures.class.getClassLoader().getResourceAsStream(DIR + file)) {
      return (ObjectNode) STRICT.readTree(in);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  /** Builds a catalogue from the fixture files after {@code change} edits their JSON. */
  static Catalogue changed(Consumer<Files> change) {
    Files files =
        new Files(
            json("mounts.v1.json"), json("cameras-canon.v1.json"), json("lenses-canon.v1.json"));
    change.accept(files);
    return new Catalogue(
        STRICT.treeToValue(files.mounts(), CatalogueFiles.MountFile.class).mounts(),
        STRICT.treeToValue(files.cameras(), CatalogueFiles.CameraFile.class).cameras(),
        STRICT.treeToValue(files.lenses(), CatalogueFiles.LensFile.class).lenses());
  }

  /** Builds the fixture catalogue after {@code change} edits its manufacturer-names file. */
  static Catalogue withNames(Consumer<ObjectNode> change) {
    ObjectNode names = json("manufacturers.v1.json");
    change.accept(names);
    return new Catalogue(
        1,
        STRICT.treeToValue(json("mounts.v1.json"), CatalogueFiles.MountFile.class).mounts(),
        STRICT
            .treeToValue(json("cameras-canon.v1.json"), CatalogueFiles.CameraFile.class)
            .cameras(),
        STRICT.treeToValue(json("lenses-canon.v1.json"), CatalogueFiles.LensFile.class).lenses(),
        STRICT.treeToValue(names, CatalogueFiles.ManufacturerFile.class).manufacturers());
  }

  record Files(ObjectNode mounts, ObjectNode cameras, ObjectNode lenses) {
    ObjectNode camera(String id) {
      return find(cameras, "cameras", id);
    }

    ObjectNode lens(String id) {
      return find(lenses, "lenses", id);
    }

    ObjectNode mount() {
      return (ObjectNode) mounts.get("mounts").get(0);
    }

    private static ObjectNode find(ObjectNode file, String list, String id) {
      for (var node : file.get(list)) {
        if (node.get("id").asString().equals(id)) {
          return (ObjectNode) node;
        }
      }
      throw new IllegalArgumentException("no fixture entry " + id);
    }
  }
}
