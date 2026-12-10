package com.scenesense.security;

import com.scenesense.users.Role;
import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.UUID;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

/** Issues short-lived ES256 access tokens. */
@Service
public class AccessTokenService {

  private final JwtEncoder encoder;
  private final JwtKeys keys;
  private final JwtProperties properties;
  private final Clock clock;

  public AccessTokenService(
      JwtEncoder encoder, JwtKeys keys, JwtProperties properties, Clock clock) {
    this.encoder = encoder;
    this.keys = keys;
    this.properties = properties;
    this.clock = clock;
  }

  public IssuedAccessToken issue(String userId, Collection<Role> roles) {
    Instant now = Instant.now(clock);
    Instant expiresAt = now.plus(properties.accessTtl());
    JwtClaimsSet claims =
        JwtClaimsSet.builder()
            .issuer(properties.issuer())
            .subject(userId)
            .issuedAt(now)
            .expiresAt(expiresAt)
            .id(UUID.randomUUID().toString())
            .claim("roles", roles.stream().map(Role::name).sorted().toList())
            .build();
    JwsHeader header =
        JwsHeader.with(SignatureAlgorithm.ES256).keyId(keys.jwk().getKeyID()).build();
    String token = encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    return new IssuedAccessToken(token, expiresAt, properties.accessTtl().toSeconds());
  }

  public record IssuedAccessToken(String value, Instant expiresAt, long expiresInSeconds) {}
}
