package com.scenesense.knowledge;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;

/**
 * Splits guides into passages (PHASE-6-PLAN K5): one per section, or several when a section is
 * longer than the limit, cut between paragraphs and lists, never inside one.
 */
public final class Chunker {

  private final int maxCharacters;

  public Chunker(int maxCharacters) {
    this.maxCharacters = maxCharacters;
  }

  public List<KnowledgeChunk> chunks(Guide guide, Instant now) {
    List<KnowledgeChunk> chunks = new ArrayList<>();
    for (Guide.Section section : guide.sections()) {
      List<String> parts = new ArrayList<>();
      StringBuilder current = new StringBuilder();
      for (Guide.Block block : section.blocks()) {
        String text = block.plainText();
        if (current.length() > 0 && current.length() + 2 + text.length() > maxCharacters) {
          parts.add(current.toString());
          current.setLength(0);
        }
        if (current.length() > 0) {
          current.append("\n\n");
        }
        current.append(text);
      }
      parts.add(current.toString());
      Guide.Tags t = section.tags();
      var tags =
          new KnowledgeChunk.Tags(
              List.of(guide.topic()), t.settings(), t.intents(), t.scenes(), t.challenges());
      for (int n = 0; n < parts.size(); n++) {
        String text = parts.get(n);
        chunks.add(
            new KnowledgeChunk(
                guide.slug() + "#" + section.anchor() + "#" + n,
                guide.sources().getFirst(),
                guide.slug(),
                guide.version(),
                section.heading(),
                section.anchor(),
                text,
                tags,
                guide.status(),
                hash(section.heading() + "\n" + text),
                null,
                null,
                now));
      }
    }
    return chunks;
  }

  static String hash(String text) {
    try {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      return HexFormat.of().formatHex(digest.digest(text.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }
}
