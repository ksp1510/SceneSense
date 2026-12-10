package com.scenesense.security;

import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.springframework.stereotype.Component;

/**
 * Bucket4j token buckets held in a bounded LRU map. Per instance: behind a load balancer with N
 * instances the effective limit is up to N times higher until a shared store is introduced.
 */
@Component
public class InMemoryRateLimiter implements RateLimiter {

  private static final int MAX_KEYS = 100_000;

  private final RateLimitProperties properties;
  private final Map<String, Bucket> buckets =
      Collections.synchronizedMap(
          new LinkedHashMap<>(1024, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, Bucket> eldest) {
              return size() > MAX_KEYS;
            }
          });

  public InMemoryRateLimiter(RateLimitProperties properties) {
    this.properties = properties;
  }

  @Override
  public Decision tryAcquire(RateLimitPolicy policy, String key) {
    if (!properties.enabled()) {
      return Decision.allow();
    }
    Bucket bucket = buckets.computeIfAbsent(key, k -> newBucket(policy));
    var probe = bucket.tryConsumeAndReturnRemaining(1);
    if (probe.isConsumed()) {
      return Decision.allow();
    }
    long seconds = Math.max(1, TimeUnit.NANOSECONDS.toSeconds(probe.getNanosToWaitForRefill()) + 1);
    return new Decision(false, seconds);
  }

  private static Bucket newBucket(RateLimitPolicy policy) {
    return Bucket.builder()
        .addLimit(
            Bandwidth.builder()
                .capacity(policy.capacity())
                .refillIntervally(policy.capacity(), policy.period())
                .build())
        .build();
  }
}
