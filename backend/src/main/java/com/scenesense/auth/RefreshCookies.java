package com.scenesense.auth;

import com.scenesense.security.JwtProperties;
import java.time.Duration;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

/**
 * Builds the refresh-token cookie: httpOnly (not readable by scripts), SameSite=Strict (not sent on
 * cross-site requests, which is the CSRF defence for the cookie-authenticated endpoints) and scoped
 * to the auth path so it is never sent with other API calls.
 */
@Component
public class RefreshCookies {

  static final String PATH = "/api/v1/auth";

  private final AuthProperties.Cookie cookie;
  private final Duration ttl;

  public RefreshCookies(AuthProperties properties, JwtProperties jwtProperties) {
    this.cookie = properties.refreshCookie();
    this.ttl = jwtProperties.refreshTtl();
  }

  public String name() {
    return cookie.name();
  }

  public ResponseCookie create(String value) {
    return base(value).maxAge(ttl).build();
  }

  public ResponseCookie clear() {
    return base("").maxAge(Duration.ZERO).build();
  }

  private ResponseCookie.ResponseCookieBuilder base(String value) {
    return ResponseCookie.from(cookie.name(), value)
        .httpOnly(true)
        .secure(cookie.secure())
        .sameSite("Strict")
        .path(PATH);
  }
}
