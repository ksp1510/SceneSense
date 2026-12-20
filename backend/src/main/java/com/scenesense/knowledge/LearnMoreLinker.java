package com.scenesense.knowledge;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Chooses "Learn more" sections for a recommended setting from the guides' tags (PHASE-6-PLAN K9).
 * Deterministic and free: the same setting, intent and scene always give the same links, and no
 * model is involved. Only sections tagged with the setting qualify; among them, a matching intent,
 * the scene and each matching challenge count equally, the setting's own topic breaks ties, then
 * the guides' order. A section must match something or belong to the setting's own guide, and a
 * genre guide (landscape, portrait, wildlife, night, macro) qualifies only for its own kinds of
 * scene or a section tagged with the chosen intent. At most one section per guide, so two links
 * lead to two different guides.
 */
public final class LearnMoreLinker {

  public static final int MAX_LINKS = 2;

  /** The topic whose guide is about each setting. */
  private static final Map<String, String> OWN_TOPIC =
      Map.of(
          "APERTURE", "APERTURE",
          "SHUTTER_SPEED", "SHUTTER_SPEED",
          "ISO", "ISO",
          "FOCUS_MODE", "FOCUS",
          "FOCUS_AREA", "FOCUS",
          "METERING", "METERING",
          "EXPOSURE_COMPENSATION", "METERING",
          "WHITE_BALANCE", "WHITE_BALANCE",
          "SHOOTING_MODE", "WORKFLOWS");

  /** The scenes each genre guide is written for. */
  private static final Map<String, Set<String>> GENRE_SCENES =
      Map.of(
          "LANDSCAPE", Set.of("LANDSCAPE", "CITYSCAPE"),
          "PORTRAIT", Set.of("PORTRAIT", "GROUP"),
          "WILDLIFE", Set.of("WILDLIFE", "PET"),
          "NIGHT", Set.of("NIGHT_SKY", "CITYSCAPE"),
          "MACRO", Set.of("MACRO_CLOSE_UP"));

  public record Link(
      String guideSlug, String guideTitle, String anchor, String heading, Guide.Status status) {}

  private record Candidate(Link link, int score, int guideOrder, int sectionOrder) {}

  private final KnowledgeLibrary library;
  private final boolean showDrafts;

  public LearnMoreLinker(KnowledgeLibrary library, boolean showDrafts) {
    this.library = library;
    this.showDrafts = showDrafts;
  }

  /**
   * @param setting a {@code Setting} name
   * @param intent a {@code CreativeIntent} name
   * @param scene a {@code SceneCategory} name, or null
   * @param challenges {@code Challenge} names
   */
  public List<Link> links(String setting, String intent, String scene, List<String> challenges) {
    List<Candidate> candidates = new ArrayList<>();
    List<Guide> guides = library.guides();
    for (int g = 0; g < guides.size(); g++) {
      Guide guide = guides.get(g);
      if (!showDrafts && guide.status() != Guide.Status.REVIEWED) {
        continue;
      }
      for (int s = 0; s < guide.sections().size(); s++) {
        Guide.Section section = guide.sections().get(s);
        Guide.Tags tags = section.tags();
        if (!tags.settings().contains(setting)) {
          continue;
        }
        boolean intentMatch = intent != null && tags.intents().contains(intent);
        Set<String> genre = GENRE_SCENES.get(guide.topic());
        if (genre != null && !genre.contains(scene) && !intentMatch) {
          continue;
        }
        int score = 0;
        if (intentMatch) {
          score += 4;
        }
        if (scene != null && tags.scenes().contains(scene)) {
          score += 4;
        }
        score += 4 * (int) challenges.stream().filter(tags.challenges()::contains).count();
        boolean ownTopic = guide.topic().equals(OWN_TOPIC.get(setting));
        if (score == 0 && !ownTopic) {
          continue;
        }
        if (ownTopic) {
          score += 1;
        }
        candidates.add(
            new Candidate(
                new Link(
                    guide.slug(),
                    guide.title(),
                    section.anchor(),
                    section.heading(),
                    guide.status()),
                score,
                g,
                s));
      }
    }
    candidates.sort(
        Comparator.comparingInt(Candidate::score)
            .reversed()
            .thenComparingInt(Candidate::guideOrder)
            .thenComparingInt(Candidate::sectionOrder));
    List<Link> links = new ArrayList<>();
    Set<String> usedGuides = new HashSet<>();
    for (Candidate c : candidates) {
      if (links.size() == MAX_LINKS) {
        break;
      }
      if (usedGuides.add(c.link().guideSlug())) {
        links.add(c.link());
      }
    }
    return List.copyOf(links);
  }
}
