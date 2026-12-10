package com.scenesense.auth;

import com.scenesense.common.error.ApiException;
import com.scenesense.common.error.ErrorCode;
import com.scenesense.users.UserResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.WebUtils;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

  private final AuthService authService;
  private final RefreshCookies cookies;

  public AuthController(AuthService authService, RefreshCookies cookies) {
    this.authService = authService;
    this.cookies = cookies;
  }

  /**
   * Returns 202 whether or not an account was created, so that registration does not reveal which
   * emails have accounts. The client signs in next.
   */
  @PostMapping("/register")
  public ResponseEntity<Void> register(
      @Valid @RequestBody RegisterRequest request, HttpServletRequest http) {
    authService.register(request, http.getRemoteAddr());
    return ResponseEntity.status(HttpStatus.ACCEPTED).build();
  }

  @PostMapping("/login")
  public ResponseEntity<AuthResponse> login(
      @Valid @RequestBody LoginRequest request, HttpServletRequest http) {
    var session =
        authService.login(request, http.getRemoteAddr(), http.getHeader(HttpHeaders.USER_AGENT));
    return withSession(session);
  }

  @PostMapping("/refresh")
  public ResponseEntity<AuthResponse> refresh(HttpServletRequest http, HttpServletResponse res) {
    try {
      var session =
          authService.refresh(
              cookieValue(http), http.getRemoteAddr(), http.getHeader(HttpHeaders.USER_AGENT));
      return withSession(session);
    } catch (ApiException e) {
      // An invalid session is cleared from the browser; a rate-limited one is kept.
      if (e.code() == ErrorCode.TOKEN_INVALID) {
        res.addHeader(HttpHeaders.SET_COOKIE, cookies.clear().toString());
      }
      throw e;
    }
  }

  @PostMapping("/logout")
  public ResponseEntity<Void> logout(HttpServletRequest http) {
    authService.logout(cookieValue(http));
    return ResponseEntity.noContent()
        .header(HttpHeaders.SET_COOKIE, cookies.clear().toString())
        .build();
  }

  private ResponseEntity<AuthResponse> withSession(AuthService.Session session) {
    var body =
        new AuthResponse(
            session.accessToken().value(),
            "Bearer",
            session.accessToken().expiresInSeconds(),
            UserResponse.from(session.user()));
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noStore())
        .header(HttpHeaders.SET_COOKIE, cookies.create(session.refreshToken().value()).toString())
        .body(body);
  }

  private String cookieValue(HttpServletRequest http) {
    var cookie = WebUtils.getCookie(http, cookies.name());
    return cookie == null ? null : cookie.getValue();
  }
}
