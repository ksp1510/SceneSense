package com.scenesense.knowledge;

import java.util.List;

/**
 * A SceneSense guide, parsed from its Markdown file (PHASE-6-PLAN K4). Text is plain: paragraphs
 * and bullet lists, no inline markup, so nothing needs sanitising before it is shown.
 *
 * @param sources ids in the source registry; the first is the guide's own source
 */
public record Guide(
    String resource,
    String slug,
    String title,
    String topic,
    String summary,
    Status status,
    int version,
    List<String> sources,
    List<Section> sections) {

  public enum Status {
    DRAFT,
    REVIEWED
  }

  public record Section(String heading, String anchor, Tags tags, List<Block> blocks) {}

  /** A paragraph ({@code text}) or a bullet list ({@code items}). */
  public record Block(Type type, String text, List<String> items) {
    public enum Type {
      PARAGRAPH,
      LIST
    }

    static Block paragraph(String text) {
      return new Block(Type.PARAGRAPH, text, null);
    }

    static Block list(List<String> items) {
      return new Block(Type.LIST, null, List.copyOf(items));
    }

    /** As plain text, for search and embeddings. */
    String plainText() {
      return type == Type.PARAGRAPH
          ? text
          : String.join("\n", items.stream().map(i -> "- " + i).toList());
    }
  }

  /** What a section is about, for filters and Learn more links (K9). */
  public record Tags(
      List<String> settings, List<String> intents, List<String> scenes, List<String> challenges) {
    public static final Tags NONE = new Tags(List.of(), List.of(), List.of(), List.of());
  }
}
