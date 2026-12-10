package com.scenesense.security;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.nimbusds.jose.proc.JWSVerificationKeySelector;
import com.nimbusds.jose.proc.SecurityContext;
import com.nimbusds.jwt.proc.DefaultJWTProcessor;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

@Configuration(proxyBeanMethods = false)
public class JwtConfig {

  /** OAuth2 error code used to tell an expired token apart from an otherwise invalid one. */
  public static final String TOKEN_EXPIRED_ERROR = "token_expired";

  private static final Duration CLOCK_SKEW = Duration.ofSeconds(30);

  @Bean
  JwtKeys jwtKeys(JwtProperties properties) {
    return JwtKeys.from(properties);
  }

  @Bean
  JwtEncoder jwtEncoder(JwtKeys keys) {
    return new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(keys.jwk())));
  }

  @Bean
  JwtDecoder jwtDecoder(JwtKeys keys, JwtProperties properties, Clock clock) {
    var processor = new DefaultJWTProcessor<SecurityContext>();
    processor.setJWSKeySelector(
        new JWSVerificationKeySelector<>(
            JWSAlgorithm.ES256, new ImmutableJWKSet<>(new JWKSet(keys.publicJwk()))));
    // Claim checks are done by Spring validators below, so expiry gets a distinct error code.
    processor.setJWTClaimsSetVerifier((claims, context) -> {});
    var decoder = new NimbusJwtDecoder(processor);
    decoder.setJwtValidator(
        new DelegatingOAuth2TokenValidator<>(
            List.of(
                new ExpiryValidator(clock),
                new JwtIssuerValidator(properties.issuer()),
                requiredClaims())));
    return decoder;
  }

  private static OAuth2TokenValidator<Jwt> requiredClaims() {
    return jwt ->
        jwt.getSubject() != null && jwt.getClaimAsStringList("roles") != null
            ? OAuth2TokenValidatorResult.success()
            : OAuth2TokenValidatorResult.failure(
                new OAuth2Error("invalid_token", "Required claims are missing", null));
  }

  /** Rejects tokens without {@code exp}, expired tokens, and tokens issued in the future. */
  static final class ExpiryValidator implements OAuth2TokenValidator<Jwt> {
    private final Clock clock;

    ExpiryValidator(Clock clock) {
      this.clock = clock;
    }

    @Override
    public OAuth2TokenValidatorResult validate(Jwt jwt) {
      var now = clock.instant();
      if (jwt.getExpiresAt() == null) {
        return OAuth2TokenValidatorResult.failure(
            new OAuth2Error("invalid_token", "Token has no expiry", null));
      }
      if (now.minus(CLOCK_SKEW).isAfter(jwt.getExpiresAt())) {
        return OAuth2TokenValidatorResult.failure(
            new OAuth2Error(TOKEN_EXPIRED_ERROR, "Token has expired", null));
      }
      if (jwt.getIssuedAt() != null && now.plus(CLOCK_SKEW).isBefore(jwt.getIssuedAt())) {
        return OAuth2TokenValidatorResult.failure(
            new OAuth2Error("invalid_token", "Token used before its issue time", null));
      }
      return OAuth2TokenValidatorResult.success();
    }
  }
}
