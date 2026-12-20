package com.scenesense.knowledge;

import java.util.List;

/**
 * The knowledge index and source registry as stored in versioned JSON files (PHASE-6-PLAN §3.1).
 */
public final class KnowledgeFiles {

  private KnowledgeFiles() {}

  /**
   * @param sources the source registry resource
   * @param topics the Learning Centre topics, in display order (PRD §3.E)
   * @param guides guide resources (Markdown with front matter)
   */
  public record Index(int version, String sources, List<Topic> topics, List<String> guides) {}

  public record Topic(String id, String title, String summary) {}

  public record SourceFile(int version, List<Source> sources) {}

  /**
   * One source and what SceneSense may do with it.
   *
   * @param ingest whether its text may be stored and searched; only for {@code OWNED} or {@code
   *     PERMISSION_GRANTED}
   * @param note why it is or isn't ingested, for reviewers
   */
  public record Source(
      String id,
      String title,
      String publisher,
      SourceType type,
      String url,
      String version,
      String published,
      Licence licence,
      boolean ingest,
      String manufacturer,
      List<String> cameraModels,
      String note) {}

  public enum SourceType {
    SCENESENSE_GUIDE,
    HANDBOOK,
    MANUFACTURER_MANUAL,
    MANUFACTURER_PAGE,
    REFERENCE
  }

  public enum Licence {
    OWNED,
    PERMISSION_GRANTED,
    LINK_ONLY,
    PERMISSION_PENDING;

    public boolean allowsIngestion() {
      return this == OWNED || this == PERMISSION_GRANTED;
    }
  }
}
