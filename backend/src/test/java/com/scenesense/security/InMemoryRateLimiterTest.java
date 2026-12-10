package com.scenesense.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import org.junit.jupiter.api.Test;

class InMemoryRateLimiterTest {

  private final RateLimitPolicy threePerHour = new RateLimitPolicy(3, Duration.ofHours(1));

  private RateLimitProperties props(boolean enabled) {
    return new RateLimitProperties(enabled, threePerHour, threePerHour, threePerHour, threePerHour);
  }

  @Test
  void allowsUpToCapacityThenRejectsWithRetryAfter() {
    var limiter = new InMemoryRateLimiter(props(true));
    for (int i = 0; i < 3; i++) {
      assertThat(limiter.tryAcquire(threePerHour, "k").allowed()).isTrue();
    }
    var rejected = limiter.tryAcquire(threePerHour, "k");
    assertThat(rejected.allowed()).isFalse();
    assertThat(rejected.retryAfterSeconds()).isBetween(1L, 3601L);
  }

  @Test
  void keysAreIndependent() {
    var limiter = new InMemoryRateLimiter(props(true));
    for (int i = 0; i < 3; i++) {
      limiter.tryAcquire(threePerHour, "a");
    }
    assertThat(limiter.tryAcquire(threePerHour, "b").allowed()).isTrue();
  }

  @Test
  void disabledLimiterAlwaysAllows() {
    var limiter = new InMemoryRateLimiter(props(false));
    for (int i = 0; i < 10; i++) {
      assertThat(limiter.tryAcquire(threePerHour, "k").allowed()).isTrue();
    }
  }
}
