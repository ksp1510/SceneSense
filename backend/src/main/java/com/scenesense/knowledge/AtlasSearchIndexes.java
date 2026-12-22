package com.scenesense.knowledge;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.bson.Document;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.mongodb.core.MongoTemplate;

/**
 * Creates the knowledge base's Atlas search indexes when they are missing (step 6d), from the
 * definitions in {@code knowledge/atlas/}. An existing index is left as it is, even if its
 * definition differs: changing one is the owner's decision, made in Atlas. Atlas builds new indexes
 * in the background; until they are ready, searches fall back to in-memory retrieval.
 */
public class AtlasSearchIndexes {

  private static final Logger log = LoggerFactory.getLogger(AtlasSearchIndexes.class);
  static final String COLLECTION = "knowledge_chunks";

  private final MongoTemplate mongo;
  private final AtlasSearchProperties properties;

  public AtlasSearchIndexes(MongoTemplate mongo, AtlasSearchProperties properties) {
    this.mongo = mongo;
    this.properties = properties;
  }

  /** The index definitions this version expects, by name. */
  List<Document> definitions() {
    Document vector = Document.parse(resource("knowledge/atlas/knowledge_vector.json"));
    for (Object field : vector.getList("fields", Object.class)) {
      Document f = (Document) field;
      if ("vector".equals(f.getString("type"))) {
        f.put("numDimensions", properties.dimensions());
      }
    }
    return List.of(
        new Document("name", properties.vectorIndex())
            .append("type", "vectorSearch")
            .append("definition", vector),
        new Document("name", properties.textIndex())
            .append("type", "search")
            .append("definition", Document.parse(resource("knowledge/atlas/knowledge_text.json"))));
  }

  /** Startup: failures are logged, not thrown, so the application still starts. */
  public void ensureQuietly() {
    if (!properties.manageIndexes()) {
      log.info("Atlas search indexes are managed outside the application");
      return;
    }
    try {
      ensure();
    } catch (RuntimeException e) {
      log.error(
          "Could not check or create the Atlas search indexes; searches fall back to memory", e);
    }
  }

  void ensure() {
    if (!mongo.collectionExists(COLLECTION)) {
      mongo.createCollection(COLLECTION);
    }
    Set<String> existing = new HashSet<>();
    for (Document index :
        mongo
            .getCollection(COLLECTION)
            .aggregate(List.of(new Document("$listSearchIndexes", new Document())))) {
      existing.add(index.getString("name"));
      log.info("Atlas search index {}: {}", index.getString("name"), index.getString("status"));
    }
    List<Document> missing = new ArrayList<>();
    for (Document definition : definitions()) {
      if (!existing.contains(definition.getString("name"))) {
        missing.add(definition);
      }
    }
    if (missing.isEmpty()) {
      return;
    }
    mongo.executeCommand(
        new Document("createSearchIndexes", COLLECTION).append("indexes", missing));
    log.info(
        "Created Atlas search indexes {}; Atlas builds them in the background",
        missing.stream().map(d -> d.getString("name")).toList());
  }

  private static String resource(String path) {
    try (var in = new ClassPathResource(path).getInputStream()) {
      return new String(in.readAllBytes(), StandardCharsets.UTF_8);
    } catch (IOException e) {
      throw new UncheckedIOException("Missing resource " + path, e);
    }
  }
}
