package com.scenesense.auth;

import static org.springframework.data.mongodb.core.query.Criteria.where;

import com.scenesense.auth.RefreshToken.RevocationReason;
import com.scenesense.common.error.ApiException;
import com.scenesense.common.error.ErrorCode;
import com.scenesense.security.JwtProperties;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;

/** Issues, rotates and revokes refresh tokens. See {@link RefreshToken}. */
@Service
public class RefreshTokenService {

  private static final Logger log = LoggerFactory.getLogger(RefreshTokenService.class);
  private static final int TOKEN_BYTES = 32;
  private static final int MAX_USER_AGENT = 200;

  private final MongoTemplate mongo;
  private final JwtProperties jwtProperties;
  private final Clock clock;
  private final SecureRandom random = new SecureRandom();

  public RefreshTokenService(MongoTemplate mongo, JwtProperties jwtProperties, Clock clock) {
    this.mongo = mongo;
    this.jwtProperties = jwtProperties;
    this.clock = clock;
  }

  /** Starts a new token family, at login. */
  public IssuedRefreshToken issueNewFamily(String userId, String userAgent) {
    return issue(userId, UUID.randomUUID().toString(), userAgent);
  }

  /**
   * Exchanges a refresh token for its successor. The presented token is revoked atomically, so of
   * two concurrent requests with the same token only one succeeds. Presenting a token that was
   * already rotated is treated as theft: the whole family is revoked.
   */
  public Rotation rotate(String rawToken, String userAgent) {
    String hash = hash(rawToken);
    Instant now = Instant.now(clock);
    RefreshToken current =
        mongo.findAndModify(
            Query.query(
                where("tokenHash").is(hash).and("revokedAt").is(null).and("expiresAt").gt(now)),
            new Update().set("revokedAt", now).set("revocationReason", RevocationReason.ROTATED),
            FindAndModifyOptions.options().returnNew(false),
            RefreshToken.class);
    if (current == null) {
      RefreshToken existing =
          mongo.findOne(Query.query(where("tokenHash").is(hash)), RefreshToken.class);
      if (existing != null && existing.getRevocationReason() == RevocationReason.ROTATED) {
        long revoked = revokeFamily(existing.getFamilyId(), RevocationReason.REUSE_DETECTED);
        log.warn(
            "Refresh token reuse detected for user {} (family {}); revoked {} token(s)",
            existing.getUserId(),
            existing.getFamilyId(),
            revoked);
      }
      throw invalid();
    }
    IssuedRefreshToken next = issue(current.getUserId(), current.getFamilyId(), userAgent);
    mongo.updateFirst(
        Query.query(where("_id").is(current.getId())),
        new Update().set("replacedBy", next.id()),
        RefreshToken.class);
    return new Rotation(current.getUserId(), current.getFamilyId(), next);
  }

  /** Revokes the family of the presented token, if the token is known. Used at logout. */
  public void revokeFamilyOf(String rawToken, RevocationReason reason) {
    RefreshToken token =
        mongo.findOne(Query.query(where("tokenHash").is(hash(rawToken))), RefreshToken.class);
    if (token != null) {
      revokeFamily(token.getFamilyId(), reason);
    }
  }

  public long revokeFamily(String familyId, RevocationReason reason) {
    return mongo
        .updateMulti(
            Query.query(where("familyId").is(familyId).and("revokedAt").is(null)),
            new Update().set("revokedAt", Instant.now(clock)).set("revocationReason", reason),
            RefreshToken.class)
        .getModifiedCount();
  }

  private IssuedRefreshToken issue(String userId, String familyId, String userAgent) {
    byte[] bytes = new byte[TOKEN_BYTES];
    random.nextBytes(bytes);
    String raw = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    Instant now = Instant.now(clock);
    Instant expiresAt = now.plus(jwtProperties.refreshTtl());
    RefreshToken saved =
        mongo.insert(
            new RefreshToken(hash(raw), userId, familyId, now, expiresAt, truncate(userAgent)));
    return new IssuedRefreshToken(saved.getId(), raw, expiresAt);
  }

  static String hash(String rawToken) {
    try {
      byte[] digest =
          MessageDigest.getInstance("SHA-256").digest(rawToken.getBytes(StandardCharsets.UTF_8));
      return HexFormat.of().formatHex(digest);
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }

  private static String truncate(String userAgent) {
    if (userAgent == null) {
      return null;
    }
    return userAgent.length() <= MAX_USER_AGENT
        ? userAgent
        : userAgent.substring(0, MAX_USER_AGENT);
  }

  private static ApiException invalid() {
    return new ApiException(ErrorCode.TOKEN_INVALID, "The session has expired. Sign in again.");
  }

  public record IssuedRefreshToken(String id, String value, Instant expiresAt) {}

  public record Rotation(String userId, String familyId, IssuedRefreshToken token) {}
}
