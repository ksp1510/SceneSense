package com.scenesense.knowledge;

import com.scenesense.knowledge.KnowledgeFiles.Source;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * The sources, topics and guides listed by the knowledge index, checked as a whole (PHASE-6-PLAN
 * §3.1, K1, K4). Loading fails on any inconsistency, so a bad file stops startup and the build test
 * rather than reaching users.
 */
public final class KnowledgeLibrary {

  private final List<KnowledgeFiles.Topic> topics;
  private final Map<String, Source> sources;
  private final Map<String, Guide> guides;

  KnowledgeLibrary(List<KnowledgeFiles.Topic> topics, List<Source> sources, List<Guide> guides) {
    this.topics = List.copyOf(topics);
    this.sources = new LinkedHashMap<>();
    for (Source source : sources) {
      require(source.id() != null && !source.id().isBlank(), "a source has no id");
      require(this.sources.put(source.id(), source) == null, "duplicate source " + source.id());
      require(source.title() != null && !source.title().isBlank(), source.id() + " has no title");
      require(
          source.type() != null && source.licence() != null,
          source.id() + " needs type and licence");
      require(
          !source.ingest() || source.licence().allowsIngestion(),
          source.id()
              + " is marked for ingestion without permission (licence "
              + source.licence()
              + ")");
    }
    Set<String> topicIds = new HashSet<>();
    for (KnowledgeFiles.Topic topic : topics) {
      require(topicIds.add(topic.id()), "duplicate topic " + topic.id());
    }
    this.guides = new LinkedHashMap<>();
    for (Guide guide : guides) {
      String where = guide.resource();
      require(this.guides.put(guide.slug(), guide) == null, "duplicate guide slug " + guide.slug());
      require(topicIds.contains(guide.topic()), where + ": unknown topic " + guide.topic());
      for (String id : guide.sources()) {
        require(this.sources.containsKey(id), where + ": unknown source " + id);
      }
      Source own = this.sources.get(guide.sources().getFirst());
      require(
          own.ingest(),
          where + ": its first source, " + own.id() + ", isn't one SceneSense may ingest");
      Set<String> anchors = new HashSet<>();
      for (Guide.Section section : guide.sections()) {
        require(anchors.add(section.anchor()), where + ": duplicate anchor " + section.anchor());
      }
    }
  }

  /** Reads the index and everything it lists from the classpath. */
  public static KnowledgeLibrary load(String indexResource, JsonMapper mapper) {
    JsonMapper strict =
        mapper
            .rebuild()
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .enable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES)
            .enable(DeserializationFeature.FAIL_ON_MISSING_CREATOR_PROPERTIES)
            .build();
    KnowledgeFiles.Index index = strict.readValue(read(indexResource), KnowledgeFiles.Index.class);
    KnowledgeFiles.SourceFile sources =
        strict.readValue(read(index.sources()), KnowledgeFiles.SourceFile.class);
    List<Guide> guides =
        index.guides().stream()
            .map(r -> GuideParser.parse(r, new String(read(r), StandardCharsets.UTF_8)))
            .toList();
    return new KnowledgeLibrary(index.topics(), sources.sources(), guides);
  }

  public List<KnowledgeFiles.Topic> topics() {
    return topics;
  }

  public List<Guide> guides() {
    return List.copyOf(guides.values());
  }

  public Optional<Guide> guide(String slug) {
    return Optional.ofNullable(guides.get(slug));
  }

  public Optional<Source> source(String id) {
    return Optional.ofNullable(sources.get(id));
  }

  public List<Source> sources() {
    return List.copyOf(sources.values());
  }

  private static byte[] read(String resource) {
    try (InputStream in = KnowledgeLibrary.class.getClassLoader().getResourceAsStream(resource)) {
      if (in == null) {
        throw new IllegalStateException("Missing knowledge resource " + resource);
      }
      return in.readAllBytes();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private static void require(boolean condition, String message) {
    if (!condition) {
      throw new IllegalStateException("Knowledge base: " + message);
    }
  }
}
