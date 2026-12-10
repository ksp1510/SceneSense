package com.scenesense.security;

/**
 * Limits how often a key (for example "login:ip:203.0.113.7") may perform an action. The default
 * implementation is in-memory and per instance; a Redis-backed implementation can replace it for
 * multi-instance deployments without changing callers.
 */
public interface RateLimiter {

  /** Consumes one permit, or returns a rejection that says how long to wait. */
  Decision tryAcquire(RateLimitPolicy policy, String key);

  record Decision(boolean allowed, long retryAfterSeconds) {
    public static Decision allow() {
      return new Decision(true, 0);
    }
  }
}
