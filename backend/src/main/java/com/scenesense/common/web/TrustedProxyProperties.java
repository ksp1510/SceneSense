package com.scenesense.common.web;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * A reverse proxy in front of the API on another host, such as Vercel forwarding {@code /api/*} to
 * Render (docs/adr/0008-free-tier-hosting.md). Disabled when {@code secret} is empty, as it is
 * locally and when the API sits behind its own load balancer.
 *
 * <p>When enabled, {@code /api} requests must carry {@code secretHeader} with the shared secret,
 * which only the proxy can add, and the client address is read from {@code clientIpHeader}, which
 * the proxy sets. Without this, every user would appear to come from the proxy's address and share
 * one set of per-IP rate limits.
 *
 * @param secret shared with the proxy; at least 32 characters when set
 * @param secretHeader the header the proxy puts the secret in
 * @param clientIpHeader the header the proxy puts the visitor's IP address in
 */
@Validated
@ConfigurationProperties("scenesense.web.trusted-proxy")
public record TrustedProxyProperties(
    String secret, @NotBlank String secretHeader, @NotBlank String clientIpHeader) {

  public static final int MIN_SECRET_LENGTH = 32;

  public TrustedProxyProperties {
    secret = secret == null ? "" : secret.strip();
    if (!secret.isEmpty() && secret.length() < MIN_SECRET_LENGTH) {
      throw new IllegalArgumentException(
          "PROXY_SHARED_SECRET must be at least %d characters".formatted(MIN_SECRET_LENGTH));
    }
  }

  public boolean enabled() {
    return !secret.isEmpty();
  }

  @Override
  public String toString() {
    return "TrustedProxyProperties[secret=%s, secretHeader=%s, clientIpHeader=%s]"
        .formatted(enabled() ? "(set)" : "(empty)", secretHeader, clientIpHeader);
  }
}
