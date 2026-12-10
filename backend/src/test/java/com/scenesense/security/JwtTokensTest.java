package com.scenesense.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.scenesense.users.Role;
import java.security.KeyPairGenerator;
import java.security.spec.ECGenParameterSpec;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.JwtValidationException;

class JwtTokensTest {

  private static final Instant T0 = Instant.parse("2026-12-10T10:00:00Z");
  private final JwtConfig config = new JwtConfig();

  private JwtProperties properties(boolean ephemeral, String priv, String pub) {
    return new JwtProperties(
        "https://scenesense.test",
        Duration.ofMinutes(15),
        Duration.ofDays(14),
        priv,
        pub,
        ephemeral);
  }

  @Test
  void issuedTokenDecodesWithClaims() {
    var props = properties(true, null, null);
    var keys = JwtKeys.from(props);
    var clock = Clock.fixed(T0, ZoneOffset.UTC);
    var service = new AccessTokenService(config.jwtEncoder(keys), keys, props, clock);

    var issued = service.issue("user-1", Set.of(Role.USER, Role.ADMIN));
    var jwt = config.jwtDecoder(keys, props, clock).decode(issued.value());

    assertThat(jwt.getSubject()).isEqualTo("user-1");
    assertThat(jwt.getClaimAsStringList("roles")).isEqualTo(List.of("ADMIN", "USER"));
    assertThat(jwt.getExpiresAt()).isEqualTo(T0.plus(Duration.ofMinutes(15)));
    assertThat(jwt.getHeaders()).containsEntry("alg", "ES256").containsKey("kid");
    assertThat(issued.expiresInSeconds()).isEqualTo(900);
  }

  @Test
  void expiredTokenFailsWithTheExpiredErrorCode() {
    var props = properties(true, null, null);
    var keys = JwtKeys.from(props);
    var issuedClock = Clock.fixed(T0, ZoneOffset.UTC);
    var token =
        new AccessTokenService(config.jwtEncoder(keys), keys, props, issuedClock)
            .issue("user-1", Set.of(Role.USER))
            .value();

    var later = Clock.fixed(T0.plus(Duration.ofMinutes(16)), ZoneOffset.UTC);
    assertThatThrownBy(() -> config.jwtDecoder(keys, props, later).decode(token))
        .isInstanceOf(JwtValidationException.class)
        .satisfies(e ->
            assertThat(((JwtValidationException) e).getErrors())
                .anyMatch(err -> err.getErrorCode().equals(JwtConfig.TOKEN_EXPIRED_ERROR)));
  }

  @Test
  void tokenWithinClockSkewIsAccepted() {
    var props = properties(true, null, null);
    var keys = JwtKeys.from(props);
    var token =
        new AccessTokenService(
                config.jwtEncoder(keys), keys, props, Clock.fixed(T0, ZoneOffset.UTC))
            .issue("user-1", Set.of(Role.USER))
            .value();
    var justAfter = Clock.fixed(T0.plus(Duration.ofMinutes(15)).plusSeconds(20), ZoneOffset.UTC);
    assertThat(config.jwtDecoder(keys, props, justAfter).decode(token).getSubject())
        .isEqualTo("user-1");
  }

  @Test
  void tokenSignedWithAnotherKeyIsRejected() {
    var props = properties(true, null, null);
    var clock = Clock.fixed(T0, ZoneOffset.UTC);
    var keysA = JwtKeys.from(props);
    var keysB = JwtKeys.from(props);
    var token =
        new AccessTokenService(config.jwtEncoder(keysA), keysA, props, clock)
            .issue("user-1", Set.of(Role.USER))
            .value();
    assertThatThrownBy(() -> config.jwtDecoder(keysB, props, clock).decode(token))
        .isInstanceOf(org.springframework.security.oauth2.jwt.JwtException.class);
  }

  @Test
  void missingKeysWithoutEphemeralPermissionStopsStartup() {
    assertThatThrownBy(() -> JwtKeys.from(properties(false, null, null)))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("JWT_PRIVATE_KEY");
  }

  @Test
  void loadsConfiguredPemKeys() throws Exception {
    var generator = KeyPairGenerator.getInstance("EC");
    generator.initialize(new ECGenParameterSpec("secp256r1"));
    var pair = generator.generateKeyPair();
    String priv = pem("PRIVATE KEY", pair.getPrivate().getEncoded());
    String pub = pem("PUBLIC KEY", pair.getPublic().getEncoded());

    var keys = JwtKeys.from(properties(false, priv, pub));
    assertThat(keys.jwk().toECPublicKey()).isEqualTo(pair.getPublic());
  }

  @Test
  void rejectsKeysOnTheWrongCurve() throws Exception {
    var generator = KeyPairGenerator.getInstance("EC");
    generator.initialize(new ECGenParameterSpec("secp384r1"));
    var pair = generator.generateKeyPair();
    assertThatThrownBy(() ->
            JwtKeys.from(
                properties(
                    false,
                    pem("PRIVATE KEY", pair.getPrivate().getEncoded()),
                    pem("PUBLIC KEY", pair.getPublic().getEncoded()))))
        .isInstanceOf(IllegalStateException.class);
  }

  @Test
  void rejectsMalformedPem() {
    assertThatThrownBy(() -> JwtKeys.from(properties(false, "not a key", "also not a key")))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("not a valid EC P-256");
  }

  private static String pem(String type, byte[] der) {
    return "-----BEGIN "
        + type
        + "-----\n"
        + Base64.getMimeEncoder(64, "\n".getBytes()).encodeToString(der)
        + "\n-----END "
        + type
        + "-----\n";
  }
}
