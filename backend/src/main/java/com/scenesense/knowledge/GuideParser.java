package com.scenesense.knowledge;

import com.scenesense.analysis.scene.SceneFacts;
import com.scenesense.photography.intent.CreativeIntent;
import com.scenesense.photography.model.Setting;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Parses a guide (PHASE-6-PLAN K4). Strict, like the catalogue loader: anything outside the format
 * fails with the file and line, so a bad guide stops the build test, not a user's screen.
 *
 * <pre>
 * ---
 * slug: aperture
 * title: Aperture
 * topic: APERTURE
 * summary: One sentence for the topic card.
 * status: DRAFT
 * version: 1
 * sources: scenesense-guides, some-reference
 * ---
 *
 * ## What aperture does {#what-aperture-does settings=APERTURE intents=BOKEH,PORTRAIT}
 *
 * A paragraph, wrapped
 * over lines.
 *
 * - A bullet
 * - Another
 * </pre>
 *
 * Tag keys: {@code settings}, {@code intents}, {@code scenes}, {@code challenges}; values are the
 * engine's and the scene schema's enum names. Only {@code ##} headings, paragraphs and {@code - }
 * bullets are allowed; inline markup, links, tables and other headings are refused.
 */
public final class GuideParser {

  private static final Pattern SLUG = Pattern.compile("[a-z0-9]+(-[a-z0-9]+)*");
  private static final Pattern HEADING =
      Pattern.compile("^## (.+?) \\{#([a-z0-9]+(?:-[a-z0-9]+)*)((?: [a-z]+=[A-Z0-9_,]+)*)\\}$");
  private static final Set<String> KEYS =
      Set.of("slug", "title", "topic", "summary", "status", "version", "sources");
  private static final List<String> FORBIDDEN = List.of("**", "`", "](", "<", "__");

  private static final Set<String> SETTINGS = names(Setting.values());
  private static final Set<String> INTENTS = names(CreativeIntent.values());
  private static final Set<String> SCENES = names(SceneFacts.SceneCategory.values());
  private static final Set<String> CHALLENGES = names(SceneFacts.Challenge.values());

  private GuideParser() {}

  public static Guide parse(String resource, String content) {
    List<String> lines = Arrays.asList(content.replace("\r\n", "\n").split("\n", -1));
    if (lines.isEmpty() || !lines.get(0).equals("---")) {
      throw error(resource, 1, "a guide starts with front matter between --- lines");
    }
    Map<String, String> front = new LinkedHashMap<>();
    int i = 1;
    for (; i < lines.size() && !lines.get(i).equals("---"); i++) {
      String line = lines.get(i);
      int colon = line.indexOf(':');
      if (colon < 1) {
        throw error(resource, i + 1, "expected key: value");
      }
      String key = line.substring(0, colon).strip();
      String value = line.substring(colon + 1).strip();
      if (!KEYS.contains(key)) {
        throw error(resource, i + 1, "unknown key " + key);
      }
      if (front.put(key, value) != null) {
        throw error(resource, i + 1, "duplicate key " + key);
      }
      if (value.isEmpty()) {
        throw error(resource, i + 1, key + " is empty");
      }
    }
    if (i >= lines.size()) {
      throw error(resource, lines.size(), "front matter is not closed with ---");
    }
    for (String key : KEYS) {
      if (!front.containsKey(key)) {
        throw error(resource, i + 1, "front matter needs " + key);
      }
    }
    String slug = front.get("slug");
    if (!SLUG.matcher(slug).matches()) {
      throw error(resource, 2, "slug must be lower-case words joined by hyphens");
    }
    Guide.Status status;
    try {
      status = Guide.Status.valueOf(front.get("status"));
    } catch (IllegalArgumentException e) {
      throw error(resource, 2, "status must be DRAFT or REVIEWED");
    }
    int version;
    try {
      version = Integer.parseInt(front.get("version"));
    } catch (NumberFormatException e) {
      throw error(resource, 2, "version must be a whole number");
    }
    if (version < 1) {
      throw error(resource, 2, "version starts at 1");
    }
    List<String> sources =
        Arrays.stream(front.get("sources").split(",")).map(String::strip).toList();

    List<Guide.Section> sections = new ArrayList<>();
    String heading = null;
    String anchor = null;
    Guide.Tags tags = null;
    List<Guide.Block> blocks = new ArrayList<>();
    StringBuilder paragraph = new StringBuilder();
    List<String> items = new ArrayList<>();

    for (i = i + 1; i <= lines.size(); i++) {
      String line = i < lines.size() ? lines.get(i).stripTrailing() : "";
      int number = i + 1;
      boolean end = i == lines.size();
      boolean blank = line.isBlank();
      boolean isHeading = line.startsWith("#");
      boolean isItem = line.startsWith("- ");

      // Close an open paragraph or list when the kind of line changes.
      if (paragraph.length() > 0 && (blank || isHeading || isItem || end)) {
        blocks.add(Guide.Block.paragraph(paragraph.toString()));
        paragraph.setLength(0);
      }
      // An indented line after a bullet continues that bullet.
      boolean continuesItem =
          !items.isEmpty()
              && !blank
              && !isHeading
              && !isItem
              && Character.isWhitespace(line.charAt(0));
      if (!items.isEmpty() && (blank || isHeading || (!isItem && !continuesItem) || end)) {
        blocks.add(Guide.Block.list(items));
        items.clear();
      }
      if (end || isHeading) {
        if (heading != null) {
          if (blocks.isEmpty()) {
            throw error(resource, number, "section \"" + heading + "\" has no text");
          }
          sections.add(new Guide.Section(heading, anchor, tags, List.copyOf(blocks)));
          blocks.clear();
        }
        if (end) {
          break;
        }
        Matcher m = HEADING.matcher(line);
        if (!m.matches()) {
          throw error(
              resource, number, "headings are \"## Title {#anchor key=VALUE,...}\" (level 2 only)");
        }
        heading = m.group(1).strip();
        anchor = m.group(2);
        tags = tags(resource, number, m.group(3));
        checkText(resource, number, heading);
        continue;
      }
      if (blank) {
        continue;
      }
      if (heading == null) {
        throw error(resource, number, "text must come under a ## heading");
      }
      if (line.matches("^(\\d+\\.|>|\\||\\*|\\+|!\\[|```).*")) {
        throw error(resource, number, "only paragraphs and \"- \" bullets are allowed");
      }
      checkText(resource, number, line);
      if (isItem) {
        String item = line.substring(2).strip();
        if (item.isEmpty()) {
          throw error(resource, number, "empty bullet");
        }
        items.add(item);
      } else if (!items.isEmpty()) {
        // A wrapped bullet continues on an indented line.
        int last = items.size() - 1;
        items.set(last, items.get(last) + " " + line.strip());
      } else {
        if (paragraph.length() > 0) {
          paragraph.append(' ');
        }
        paragraph.append(line.strip());
      }
    }
    if (sections.isEmpty()) {
      throw error(resource, lines.size(), "a guide needs at least one ## section");
    }
    return new Guide(
        resource,
        slug,
        front.get("title"),
        front.get("topic"),
        front.get("summary"),
        status,
        version,
        sources,
        List.copyOf(sections));
  }

  private static Guide.Tags tags(String resource, int line, String raw) {
    Map<String, List<String>> values = new LinkedHashMap<>();
    for (String pair : raw.strip().split(" ")) {
      if (pair.isEmpty()) {
        continue;
      }
      String key = pair.substring(0, pair.indexOf('='));
      List<String> list = Arrays.asList(pair.substring(pair.indexOf('=') + 1).split(","));
      Set<String> allowed =
          switch (key) {
            case "settings" -> SETTINGS;
            case "intents" -> INTENTS;
            case "scenes" -> SCENES;
            case "challenges" -> CHALLENGES;
            default -> throw error(resource, line, "unknown tag " + key);
          };
      for (String value : list) {
        if (!allowed.contains(value)) {
          throw error(resource, line, "unknown " + key + " value " + value);
        }
      }
      if (values.put(key, List.copyOf(list)) != null) {
        throw error(resource, line, "duplicate tag " + key);
      }
    }
    return new Guide.Tags(
        values.getOrDefault("settings", List.of()),
        values.getOrDefault("intents", List.of()),
        values.getOrDefault("scenes", List.of()),
        values.getOrDefault("challenges", List.of()));
  }

  private static void checkText(String resource, int line, String text) {
    for (String token : FORBIDDEN) {
      if (text.contains(token)) {
        throw error(resource, line, "plain text only: \"" + token + "\" isn't allowed");
      }
    }
  }

  private static IllegalStateException error(String resource, int line, String message) {
    return new IllegalStateException("%s:%d: %s".formatted(resource, line, message));
  }

  private static Set<String> names(Enum<?>[] values) {
    return Arrays.stream(values).map(Enum::name).collect(Collectors.toUnmodifiableSet());
  }
}
