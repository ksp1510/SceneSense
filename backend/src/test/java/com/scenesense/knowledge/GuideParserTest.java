package com.scenesense.knowledge;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class GuideParserTest {

  private static final String FRONT =
      """
      ---
      slug: test-guide
      title: Test guide
      topic: APERTURE
      summary: A summary.
      status: DRAFT
      version: 3
      sources: test-guides, test-reference
      ---
      """;

  private static Guide parse(String body) {
    return GuideParser.parse("test.md", FRONT + body);
  }

  @Test
  void readsFrontMatterSectionsTagsParagraphsAndLists() {
    Guide guide =
        parse(
            """

            ## First {#first settings=APERTURE,ISO intents=BOKEH scenes=PORTRAIT challenges=LOW_LIGHT}

            One paragraph
            wrapped over lines.

            - A bullet that wraps
              onto a second line.
            - Another bullet.

            ## Second {#second}

            Text.
            """);
    assertThat(guide.slug()).isEqualTo("test-guide");
    assertThat(guide.status()).isEqualTo(Guide.Status.DRAFT);
    assertThat(guide.version()).isEqualTo(3);
    assertThat(guide.sources()).containsExactly("test-guides", "test-reference");
    assertThat(guide.sections()).hasSize(2);

    Guide.Section first = guide.sections().getFirst();
    assertThat(first.heading()).isEqualTo("First");
    assertThat(first.anchor()).isEqualTo("first");
    assertThat(first.tags().settings()).containsExactly("APERTURE", "ISO");
    assertThat(first.tags().intents()).containsExactly("BOKEH");
    assertThat(first.tags().scenes()).containsExactly("PORTRAIT");
    assertThat(first.tags().challenges()).containsExactly("LOW_LIGHT");
    assertThat(first.blocks()).hasSize(2);
    assertThat(first.blocks().get(0).text()).isEqualTo("One paragraph wrapped over lines.");
    assertThat(first.blocks().get(1).items())
        .containsExactly("A bullet that wraps onto a second line.", "Another bullet.");
    assertThat(guide.sections().get(1).tags()).isEqualTo(Guide.Tags.NONE);
  }

  @ParameterizedTest
  @CsvSource(
      delimiter = '|',
      value = {
        "## Heading {#h}\\n\\nSome **bold** text. | plain text only",
        "## Heading {#h}\\n\\nSee [this](https://example.com). | plain text only",
        "## Heading {#h}\\n\\nUse `code`. | plain text only",
        "## Heading {#h settings=APERTUR}\\n\\nText. | unknown settings value APERTUR",
        "## Heading {#h colour=RED}\\n\\nText. | unknown tag colour",
        "### Small heading {#h}\\n\\nText. | headings are",
        "## No anchor\\n\\nText. | headings are",
        "Text before any heading. | text must come under a ## heading",
        "## Heading {#h}\\n\\n1. Numbered | only paragraphs",
        "## Heading {#h}\\n\\n> A quote | only paragraphs",
        "## Heading {#h}\\n\\n## Next {#n}\\n\\nText. | has no text",
        "## A {#same}\\n\\nText.\\n\\n## B {#same}\\n\\nText. | ''",
      })
  void refusesAnythingOutsideTheFormat(String body, String message) {
    String text = body.replace("\\n", "\n");
    if (message.isEmpty()) {
      // Duplicate anchors are caught by the library, which sees the whole guide.
      assertThat(parse(text).sections()).hasSize(2);
      return;
    }
    assertThatThrownBy(() -> parse(text))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageStartingWith("test.md:")
        .hasMessageContaining(message);
  }

  @Test
  void refusesBadFrontMatter() {
    assertThatThrownBy(() -> GuideParser.parse("a.md", "## Heading {#h}\n\nText."))
        .hasMessageContaining("front matter");
    assertThatThrownBy(() ->
            GuideParser.parse("a.md", FRONT.replace("status: DRAFT\n", "") + "## H {#h}\n\nText."))
        .hasMessageContaining("front matter needs status");
    assertThatThrownBy(
            () -> GuideParser.parse("a.md", FRONT.replace("DRAFT", "FINAL") + "## H {#h}\n\nT."))
        .hasMessageContaining("status must be DRAFT or REVIEWED");
    assertThatThrownBy(() ->
            GuideParser.parse(
                "a.md", FRONT.replace("slug: test-guide", "slug: Test Guide") + "## H {#h}\n\nT."))
        .hasMessageContaining("slug");
    assertThatThrownBy(() ->
            GuideParser.parse(
                "a.md", FRONT.replace("version: 3", "version: 3\nauthor: me") + "## H {#h}\n\nT."))
        .hasMessageContaining("unknown key author");
    assertThatThrownBy(() -> GuideParser.parse("a.md", FRONT))
        .hasMessageContaining("at least one ## section");
  }
}
