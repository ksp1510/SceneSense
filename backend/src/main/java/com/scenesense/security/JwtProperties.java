package com.scenesense.security;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * JWT settings (ADR-0002).
 *
 * @param issuer value of the {@code iss} claim, checked on every request
 * @param accessTtl lifetime of an access token
 * @param refreshTtl lifetime of a refresh token
 * @param privateKey PKCS#8 PEM of the ES256 (P-256) signing key
 * @param publicKey X.509 PEM of the matching public key
 * @param allowEphemeralKeys generate a throwaway key pair when no keys are configured. Allowed only
 *     outside production; every restart then invalidates all sessions.
 */
@Validated
@ConfigurationProperties("scenesense.jwt")
public record JwtProperties(
    @NotBlank String issuer,
    @NotNull Duration accessTtl,
    @NotNull Duration refreshTtl,
    String privateKey,
    String publicKey,
    boolean allowEphemeralKeys) {

  public boolean hasConfiguredKeys() {
    return privateKey != null && !privateKey.isBlank() && publicKey != null && !publicKey.isBlank();
  }
}
