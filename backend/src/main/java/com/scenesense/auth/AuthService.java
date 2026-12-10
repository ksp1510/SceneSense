package com.scenesense.auth;

import com.scenesense.auth.RefreshToken.RevocationReason;
import com.scenesense.auth.RefreshTokenService.IssuedRefreshToken;
import com.scenesense.common.error.ApiException;
import com.scenesense.common.error.ErrorCode;
import com.scenesense.security.AccessTokenService;
import com.scenesense.security.AccessTokenService.IssuedAccessToken;
import com.scenesense.security.RateLimitPolicy;
import com.scenesense.security.RateLimitProperties;
import com.scenesense.security.RateLimiter;
import com.scenesense.users.EmailAddresses;
import com.scenesense.users.User;
import com.scenesense.users.UserRepository;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class AuthService {

  private static final Logger log = LoggerFactory.getLogger(AuthService.class);

  private final UserRepository users;
  private final PasswordEncoder passwordEncoder;
  private final AccessTokenService accessTokens;
  private final RefreshTokenService refreshTokens;
  private final RateLimiter rateLimiter;
  private final RateLimitProperties limits;
  private final AuthProperties properties;

  /** Compared against when the email is unknown, so both paths cost one hash verification. */
  private final String dummyHash;

  public AuthService(
      UserRepository users,
      PasswordEncoder passwordEncoder,
      AccessTokenService accessTokens,
      RefreshTokenService refreshTokens,
      RateLimiter rateLimiter,
      RateLimitProperties limits,
      AuthProperties properties) {
    this.users = users;
    this.passwordEncoder = passwordEncoder;
    this.accessTokens = accessTokens;
    this.refreshTokens = refreshTokens;
    this.rateLimiter = rateLimiter;
    this.limits = limits;
    this.properties = properties;
    this.dummyHash = passwordEncoder.encode("scenesense-timing-equaliser");
  }

  /**
   * Creates an account. The outcome is the same whether or not the email is already registered, so
   * the endpoint cannot be used to discover accounts; an existing account is left untouched.
   */
  public void register(RegisterRequest request, String clientIp) {
    limit(limits.registerPerIp(), "register:ip:" + clientIp);
    if (!properties.registrationEnabled()) {
      throw new ApiException(ErrorCode.REGISTRATION_DISABLED, "Registration is currently closed.");
    }
    String email = EmailAddresses.normalise(request.email());
    String displayName = request.displayName().strip();
    PasswordPolicy.check(request.password(), email, displayName);
    String hash = passwordEncoder.encode(request.password());
    if (users.findByEmail(email).isPresent()) {
      log.info("Registration attempted for an existing account");
      return;
    }
    try {
      users.save(new User(email, hash, displayName));
    } catch (DuplicateKeyException e) {
      log.info("Concurrent registration for the same email; keeping the first");
    }
  }

  public Session login(LoginRequest request, String clientIp, String userAgent) {
    String email = EmailAddresses.normalise(request.email());
    limit(limits.loginPerIp(), "login:ip:" + clientIp);
    limit(limits.loginPerEmail(), "login:email:" + email);

    Optional<User> found = users.findByEmail(email);
    boolean matches =
        passwordEncoder.matches(
            request.password(), found.map(User::getPasswordHash).orElse(dummyHash));
    if (found.isEmpty() || !matches || !found.get().isActive()) {
      throw new ApiException(ErrorCode.INVALID_CREDENTIALS, "The email or password is incorrect.");
    }
    User user = found.get();
    if (passwordEncoder.upgradeEncoding(user.getPasswordHash())) {
      user.setPasswordHash(passwordEncoder.encode(request.password()));
      user = users.save(user);
    }
    IssuedRefreshToken refresh = refreshTokens.issueNewFamily(user.getId(), userAgent);
    return new Session(user, accessTokens.issue(user.getId(), user.getRoles()), refresh);
  }

  public Session refresh(String rawRefreshToken, String clientIp, String userAgent) {
    limit(limits.refreshPerIp(), "refresh:ip:" + clientIp);
    if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
      throw new ApiException(ErrorCode.TOKEN_INVALID, "No session to refresh. Sign in again.");
    }
    var rotation = refreshTokens.rotate(rawRefreshToken, userAgent);
    Optional<User> user = users.findById(rotation.userId()).filter(User::isActive);
    if (user.isEmpty()) {
      refreshTokens.revokeFamily(rotation.familyId(), RevocationReason.ACCOUNT_UNAVAILABLE);
      throw new ApiException(ErrorCode.TOKEN_INVALID, "The account is not available.");
    }
    User u = user.get();
    return new Session(u, accessTokens.issue(u.getId(), u.getRoles()), rotation.token());
  }

  public void logout(String rawRefreshToken) {
    if (rawRefreshToken != null && !rawRefreshToken.isBlank()) {
      refreshTokens.revokeFamilyOf(rawRefreshToken, RevocationReason.LOGOUT);
    }
  }

  private void limit(RateLimitPolicy policy, String key) {
    var decision = rateLimiter.tryAcquire(policy, key);
    if (!decision.allowed()) {
      throw new ApiException(
          ErrorCode.RATE_LIMITED,
          "Too many attempts. Try again in " + decision.retryAfterSeconds() + " seconds.",
          List.of(),
          decision.retryAfterSeconds());
    }
  }

  public record Session(
      User user, IssuedAccessToken accessToken, IssuedRefreshToken refreshToken) {}
}
