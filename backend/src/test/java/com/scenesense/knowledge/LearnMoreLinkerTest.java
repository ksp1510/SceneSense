package com.scenesense.knowledge;

import static org.assertj.core.api.Assertions.assertThat;

import com.scenesense.photography.model.Setting;
import java.util.List;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class LearnMoreLinkerTest {

  private static final JsonMapper MAPPER = JsonMapper.builder().build();
  private static final KnowledgeLibrary FIXTURE =
      KnowledgeLibrary.load("knowledge-fixture/index.v1.json", MAPPER);
  private static final KnowledgeLibrary SHIPPED =
      KnowledgeLibrary.load("knowledge/index.v1.json", MAPPER);

  private static List<String> anchors(List<LearnMoreLinker.Link> links) {
    return links.stream().map(l -> l.guideSlug() + "#" + l.anchor()).toList();
  }

  @Test
  void prefersTheIntentThenTheSceneAndGivesTwoGuides() {
    var linker = new LearnMoreLinker(SHIPPED, true);
    assertThat(anchors(linker.links("APERTURE", "PORTRAIT", "PORTRAIT", List.of())))
        .containsExactly("aperture#background-blur", "portrait#aperture");
    assertThat(
            anchors(linker.links("SHUTTER_SPEED", "WILDLIFE", "WILDLIFE", List.of("FAST_MOTION"))))
        .containsExactly("shutter-speed#freezing-motion", "wildlife#shutter");
  }

  @Test
  void challengesBreakTiesBetweenOtherwiseEqualSections() {
    var linker = new LearnMoreLinker(SHIPPED, true);
    var withShake =
        linker.links("SHUTTER_SPEED", "BALANCED", "OTHER", List.of("CAMERA_SHAKE_RISK"));
    assertThat(anchors(withShake).getFirst()).isEqualTo("shutter-speed#camera-shake");
  }

  @Test
  void leavesOutSectionsThatMatchNothingAndGenreGuidesForOtherScenes() {
    var linker = new LearnMoreLinker(SHIPPED, true);
    // A landscape: the portrait guide's "Sharp eyes" matches nothing, so only the focus guide.
    assertThat(
            anchors(
                linker.links("FOCUS_MODE", "BALANCED", "LANDSCAPE", List.of("HIGH_DYNAMIC_RANGE"))))
        .containsExactly("focus#af-modes");
    assertThat(
            linker.links("WHITE_BALANCE", "BALANCED", "LANDSCAPE", List.of("HIGH_DYNAMIC_RANGE")))
        .noneMatch(l -> l.guideSlug().equals("portrait"));
    // A genre guide still qualifies through the chosen intent.
    assertThat(anchors(linker.links("APERTURE", "PORTRAIT", "STREET", List.of())))
        .contains("portrait#aperture");
  }

  @Test
  void everySettingHasAtLeastOneLinkInTheShippedGuides() {
    var linker = new LearnMoreLinker(SHIPPED, true);
    for (Setting setting : Setting.values()) {
      assertThat(linker.links(setting.name(), "BALANCED", "OTHER", List.of()))
          .as(setting.name())
          .isNotEmpty()
          .hasSizeLessThanOrEqualTo(LearnMoreLinker.MAX_LINKS);
    }
  }

  @Test
  void isDeterministicAndOnlyUsesSectionsTaggedWithTheSetting() {
    var linker = new LearnMoreLinker(FIXTURE, true);
    var first = linker.links("APERTURE", "BALANCED", "LANDSCAPE", List.of("HIGH_DYNAMIC_RANGE"));
    assertThat(first)
        .isEqualTo(
            linker.links("APERTURE", "BALANCED", "LANDSCAPE", List.of("HIGH_DYNAMIC_RANGE")));
    // One section per guide: the fixture has one aperture guide.
    assertThat(anchors(first)).containsExactly("aperture#what-aperture-changes");
    assertThat(linker.links("ISO", "BALANCED", "LANDSCAPE", List.of())).isEmpty();
  }

  @Test
  void leavesOutDraftsWhenTheyAreHidden() {
    assertThat(
            new LearnMoreLinker(FIXTURE, true)
                .links("SHUTTER_SPEED", "FREEZE_MOTION", null, List.of()))
        .singleElement()
        .satisfies(l -> assertThat(l.status()).isEqualTo(Guide.Status.DRAFT));
    assertThat(
            new LearnMoreLinker(FIXTURE, false)
                .links("SHUTTER_SPEED", "FREEZE_MOTION", null, List.of()))
        .isEmpty();
  }
}
