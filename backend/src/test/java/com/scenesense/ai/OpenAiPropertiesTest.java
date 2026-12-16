package com.scenesense.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.net.URI;
import java.time.Duration;
import org.junit.jupiter.api.Test;

class OpenAiPropertiesTest {

  private static OpenAiProperties of(String key, String model, OpenAiProperties.Pricing pricing) {
    return new OpenAiProperties(
        key,
        model,
        URI.create("https://api.openai.com"),
        Duration.ofSeconds(5),
        Duration.ofSeconds(60),
        2,
        "high",
        4000,
        " ",
        pricing);
  }

  @Test
  void blankKeyDisablesAnalysis() {
    var properties = of("  ", "", null);
    assertThat(properties.enabled()).isFalse();
    assertThat(properties.model()).isNull();
    assertThat(properties.reasoningEffort()).isNull();
    assertThat(properties.pricing().configured()).isFalse();
  }

  @Test
  void aKeyRequiresAModel() {
    assertThatThrownBy(() -> of("sk-secret", " ", null))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("OPENAI_MODEL");
  }

  @Test
  void toStringNeverShowsTheKey() {
    assertThat(of("sk-very-secret", "test-model", null).toString())
        .doesNotContain("sk-very-secret")
        .doesNotContain("sk-")
        .contains("apiKey=set");
  }

  @Test
  void costIsEstimatedOnlyWhenBothPricesAreSet() {
    var full = new OpenAiProperties.Pricing(new BigDecimal("1.25"), new BigDecimal("10"));
    assertThat(full.estimate(1_000_000, 100_000)).isEqualByComparingTo("2.25");
    assertThat(new OpenAiProperties.Pricing(new BigDecimal("1.25"), null).estimate(1, 1)).isNull();
  }
}
