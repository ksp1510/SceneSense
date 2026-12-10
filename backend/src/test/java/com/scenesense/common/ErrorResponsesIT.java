package com.scenesense.common;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.scenesense.support.AuthTestClient;
import com.scenesense.support.IntegrationTest;
import java.time.Instant;
import java.util.List;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.web.servlet.ResultActions;
import testendpoints.ErrorTestEndpoints;

/** Every error path returns the documented problem-detail shape. */
@Import(ErrorTestEndpoints.class)
class ErrorResponsesIT extends IntegrationTest {

  @Autowired JwtEncoder jwtEncoder;

  @Test
  void missingTokenIs401AuthenticationRequired() throws Exception {
    expectProblem(mvc.perform(get("/api/v1/users/me")), 401, "AUTHENTICATION_REQUIRED")
        .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"));
  }

  @Test
  void expiredTokenIs401TokenExpired() throws Exception {
    Instant past = Instant.now().minusSeconds(3600);
    String token = token(past, past.plusSeconds(60), "https://scenesense.app");
    expectProblem(
        mvc.perform(get("/api/v1/users/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token)),
        401,
        "TOKEN_EXPIRED");
  }

  @Test
  void tokenFromAnotherIssuerIs401TokenInvalid() throws Exception {
    Instant now = Instant.now();
    String token = token(now, now.plusSeconds(600), "https://attacker.example");
    expectProblem(
        mvc.perform(get("/api/v1/users/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token)),
        401,
        "TOKEN_INVALID");
  }

  @Test
  void garbageTokenIs401TokenInvalid() throws Exception {
    expectProblem(
        mvc.perform(
            get("/api/v1/users/me").header(HttpHeaders.AUTHORIZATION, "Bearer abc.def.ghi")),
        401,
        "TOKEN_INVALID");
  }

  @Test
  void missingRoleIs403AccessDenied() throws Exception {
    var session = AuthTestClient.registerAndLogin(mvc, "user@example.com");
    expectProblem(
        mvc.perform(get("/test/admin-only").header(HttpHeaders.AUTHORIZATION, session.bearer())),
        403,
        "ACCESS_DENIED");
  }

  @Test
  void unknownRouteIs404() throws Exception {
    var session = AuthTestClient.registerAndLogin(mvc, "user404@example.com");
    expectProblem(
        mvc.perform(
            get("/api/v1/nothing-here").header(HttpHeaders.AUTHORIZATION, session.bearer())),
        404,
        "RESOURCE_NOT_FOUND");
  }

  @Test
  void validationErrorsListEveryField() throws Exception {
    expectProblem(
            mvc.perform(
                post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content("{}")),
            400,
            "VALIDATION_FAILED")
        .andExpect(jsonPath("$.details.length()").value(2))
        .andExpect(jsonPath("$.details[0].field").value("email"))
        .andExpect(jsonPath("$.details[1].field").value("password"));
  }

  @Test
  void malformedJsonIs400MalformedRequest() throws Exception {
    expectProblem(
        mvc.perform(
            post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":")),
        400,
        "MALFORMED_REQUEST");
  }

  @Test
  void oversizedBodyIs413() throws Exception {
    String big = "{\"email\":\"" + "a".repeat(70_000) + "\",\"password\":\"x\"}";
    expectProblem(
        mvc.perform(
            post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(big)),
        413,
        "PAYLOAD_TOO_LARGE");
  }

  @Test
  void unexpectedErrorIs500WithoutInternals() throws Exception {
    var session = AuthTestClient.registerAndLogin(mvc, "user500@example.com");
    expectProblem(
            mvc.perform(get("/test/boom").header(HttpHeaders.AUTHORIZATION, session.bearer())),
            500,
            "INTERNAL_ERROR")
        .andExpect(jsonPath("$.detail").value("An unexpected error occurred."))
        .andExpect(
            org.springframework.test.web.servlet.result.MockMvcResultMatchers.content()
                .string(Matchers.not(Matchers.containsString("secret internal detail"))));
  }

  @Test
  void incomingRequestIdIsEchoedInHeaderAndBody() throws Exception {
    mvc.perform(get("/api/v1/users/me").header("X-Request-Id", "client-trace-123"))
        .andExpect(header().string("X-Request-Id", "client-trace-123"))
        .andExpect(jsonPath("$.traceId").value("client-trace-123"));
  }

  @Test
  void securityHeadersArePresent() throws Exception {
    mvc.perform(get("/api/v1/users/me"))
        .andExpect(header().string("X-Content-Type-Options", "nosniff"))
        .andExpect(header().string("X-Frame-Options", "DENY"))
        .andExpect(header().string("Referrer-Policy", "no-referrer"))
        .andExpect(
            header()
                .string("Content-Security-Policy", "default-src 'none'; frame-ancestors 'none'"));
  }

  private ResultActions expectProblem(ResultActions actions, int status, String code)
      throws Exception {
    return actions
        .andExpect(status().is(status))
        .andExpect(
            header().string(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_PROBLEM_JSON_VALUE))
        .andExpect(jsonPath("$.status").value(status))
        .andExpect(jsonPath("$.code").value(code))
        .andExpect(
            jsonPath("$.type").value(Matchers.startsWith("https://scenesense.app/problems/")))
        .andExpect(jsonPath("$.title").isString())
        .andExpect(jsonPath("$.detail").isString())
        .andExpect(jsonPath("$.timestamp").isString())
        .andExpect(jsonPath("$.details").isArray())
        .andExpect(jsonPath("$.traceId").isString())
        .andExpect(jsonPath("$.trace").doesNotExist())
        .andExpect(jsonPath("$.exception").doesNotExist());
  }

  private String token(Instant issuedAt, Instant expiresAt, String issuer) {
    var claims =
        JwtClaimsSet.builder()
            .issuer(issuer)
            .subject("000000000000000000000000")
            .issuedAt(issuedAt)
            .expiresAt(expiresAt)
            .claim("roles", List.of("USER"))
            .build();
    return jwtEncoder
        .encode(JwtEncoderParameters.from(JwsHeader.with(SignatureAlgorithm.ES256).build(), claims))
        .getTokenValue();
  }
}
