package com.scenesense.auth;

import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * A refresh token record. Only the SHA-256 hash of the token is stored. Every token belongs to a
 * family that starts at login; each refresh revokes the presented token and issues its successor in
 * the same family. Presenting an already-rotated token revokes the whole family (ADR-0002). MongoDB
 * removes records automatically once {@code expiresAt} passes (TTL index).
 */
@Document("refresh_tokens")
public class RefreshToken {

  public enum RevocationReason {
    ROTATED,
    LOGOUT,
    REUSE_DETECTED,
    ACCOUNT_UNAVAILABLE
  }

  @Id private String id;
  private String tokenHash;
  private String userId;
  private String familyId;
  private Instant createdAt;
  private Instant expiresAt;
  private Instant revokedAt;
  private RevocationReason revocationReason;
  private String replacedBy;
  private String userAgent;

  protected RefreshToken() {}

  RefreshToken(
      String tokenHash,
      String userId,
      String familyId,
      Instant createdAt,
      Instant expiresAt,
      String userAgent) {
    this.tokenHash = tokenHash;
    this.userId = userId;
    this.familyId = familyId;
    this.createdAt = createdAt;
    this.expiresAt = expiresAt;
    this.userAgent = userAgent;
  }

  public String getId() {
    return id;
  }

  public String getTokenHash() {
    return tokenHash;
  }

  public String getUserId() {
    return userId;
  }

  public String getFamilyId() {
    return familyId;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }

  public Instant getExpiresAt() {
    return expiresAt;
  }

  public Instant getRevokedAt() {
    return revokedAt;
  }

  public RevocationReason getRevocationReason() {
    return revocationReason;
  }

  public String getReplacedBy() {
    return replacedBy;
  }

  public String getUserAgent() {
    return userAgent;
  }
}
