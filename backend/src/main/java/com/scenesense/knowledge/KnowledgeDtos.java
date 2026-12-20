package com.scenesense.knowledge;

import java.util.List;

/** Knowledge API responses (PHASE-6-PLAN §4). */
public final class KnowledgeDtos {

  private KnowledgeDtos() {}

  public record GuideSummary(
      String slug, String title, String summary, Guide.Status status, int version) {}

  public record TopicDto(String id, String title, String summary, List<GuideSummary> guides) {}

  public record SourceRef(String id, String title, String publisher, String url, String type) {}

  public record GuideDto(
      String slug,
      String title,
      String topic,
      String summary,
      Guide.Status status,
      int version,
      List<SectionDto> sections,
      List<SourceRef> sources) {}

  public record SectionDto(
      String heading, String anchor, List<Guide.Block> blocks, Guide.Tags tags) {}

  public enum SearchMode {
    /** Meaning and words. */
    SEMANTIC_AND_KEYWORD,
    /** Words only: embeddings aren't configured or couldn't be computed (K10). */
    KEYWORD_ONLY
  }

  public record SearchHit(
      String guideSlug,
      String guideTitle,
      String heading,
      String anchor,
      String excerpt,
      Guide.Status status,
      SourceRef source,
      List<KnowledgeRetriever.Match> matchedBy) {}

  public record SearchResult(String query, SearchMode mode, List<SearchHit> items) {}

  /** Reading for one scene and intent. */
  public record RelatedResult(
      String sceneAnalysisId, String intent, SearchMode mode, List<SearchHit> items) {}

  public record SourceDto(
      String id,
      String title,
      String publisher,
      String type,
      String url,
      String version,
      String published,
      String licence,
      boolean ingested,
      String manufacturer,
      List<String> cameraModels) {}

  /** An Ask SceneSense question. */
  public record AskRequest(String question) {}

  /**
   * A cited answer, or NOT_COVERED with no paragraphs. Each paragraph names its citations by
   * number; {@code basedOnDrafts} is true when any cited section is not yet reviewed.
   */
  public record AnswerResult(
      String question,
      AnswerProvider.Status status,
      SearchMode mode,
      List<AnswerParagraph> paragraphs,
      List<Citation> citations,
      boolean basedOnDrafts) {}

  public record AnswerParagraph(String text, List<Integer> citations) {}

  public record Citation(
      int number,
      String guideSlug,
      String guideTitle,
      String heading,
      String anchor,
      Guide.Status status,
      SourceRef source) {}
}
