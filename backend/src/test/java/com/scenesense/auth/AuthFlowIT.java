package com.scenesense.auth;

import static com.scenesense.support.AuthTestClient.PASSWORD;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.scenesense.support.AuthTestClient;
import com.scenesense.support.AuthTestClient.Session;
import com.scenesense.support.IntegrationTest;
import com.scenesense.users.User;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

class AuthFlowIT extends IntegrationTest {

  @Test
  void registerLoginMeRefreshLogout() throws Exception {
    AuthTestClient.register(mvc, "Ada@Example.com");

    var loginResponse = AuthTestClient.login(mvc, "  ada@EXAMPLE.com ", PASSWORD);
    assertThat(loginResponse.getStatus()).isEqualTo(200);
    String body = loginResponse.getContentAsString();
    assertThat((String) JsonPath.read(body, "$.tokenType")).isEqualTo("Bearer");
    assertThat((Integer) JsonPath.read(body, "$.expiresIn")).isEqualTo(900);
    assertThat((String) JsonPath.read(body, "$.user.email")).isEqualTo("ada@example.com");
    assertThat(body).doesNotContain("passwordHash");
    assertThat(loginResponse.getHeader(HttpHeaders.CACHE_CONTROL)).contains("no-store");

    String setCookie = loginResponse.getHeader(HttpHeaders.SET_COOKIE);
    assertThat(setCookie)
        .contains("HttpOnly")
        .contains("Secure")
        .contains("SameSite=Strict")
        .contains("Path=/api/v1/auth");

    Session session = Session.from(loginResponse);
    mvc.perform(get("/api/v1/users/me").header(HttpHeaders.AUTHORIZATION, session.bearer()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.email").value("ada@example.com"))
        .andExpect(jsonPath("$.displayName").value("Test User"))
        .andExpect(jsonPath("$.roles[0]").value("USER"))
        .andExpect(jsonPath("$.preferences.experienceLevel").value("BEGINNER"));

    var refreshed = AuthTestClient.refresh(mvc, session.refreshToken());
    assertThat(refreshed.getStatus()).isEqualTo(200);
    Session next = Session.from(refreshed);
    assertThat(next.refreshToken()).isNotEqualTo(session.refreshToken());
    assertThat(next.accessToken()).isNotEqualTo(session.accessToken());

    mvc.perform(
            post("/api/v1/auth/logout")
                .cookie(new Cookie(AuthTestClient.COOKIE, next.refreshToken())))
        .andExpect(status().isNoContent())
        .andExpect(
            header()
                .string(HttpHeaders.SET_COOKIE, org.hamcrest.Matchers.containsString("Max-Age=0")));

    assertThat(AuthTestClient.refresh(mvc, next.refreshToken()).getStatus()).isEqualTo(401);
  }

  @Test
  void replayingARotatedRefreshTokenRevokesTheWholeFamily() throws Exception {
    Session session = AuthTestClient.registerAndLogin(mvc, "replay@example.com");
    Session second = Session.from(AuthTestClient.refresh(mvc, session.refreshToken()));

    var replay = AuthTestClient.refresh(mvc, session.refreshToken());
    assertThat(replay.getStatus()).isEqualTo(401);
    assertThat((String) JsonPath.read(replay.getContentAsString(), "$.code"))
        .isEqualTo("TOKEN_INVALID");
    assertThat(replay.getHeader(HttpHeaders.SET_COOKIE)).contains("Max-Age=0");

    // The legitimate successor is revoked too: the attacker and the user are both signed out.
    assertThat(AuthTestClient.refresh(mvc, second.refreshToken()).getStatus()).isEqualTo(401);
    var tokens =
        mongo.find(Query.query(Criteria.where("userId").is(session.userId())), RefreshToken.class);
    assertThat(tokens).isNotEmpty().allSatisfy(t -> assertThat(t.getRevokedAt()).isNotNull());
    assertThat(tokens)
        .anySatisfy(t ->
            assertThat(t.getRevocationReason())
                .isEqualTo(RefreshToken.RevocationReason.REUSE_DETECTED));
  }

  @Test
  void refreshTokensAreStoredOnlyAsHashes() throws Exception {
    Session session = AuthTestClient.registerAndLogin(mvc, "hash@example.com");
    var stored = mongo.findAll(RefreshToken.class);
    assertThat(stored).hasSize(1);
    assertThat(stored.getFirst().getTokenHash())
        .isEqualTo(RefreshTokenService.hash(session.refreshToken()))
        .isNotEqualTo(session.refreshToken());
  }

  @Test
  void registeringAnExistingEmailLooksTheSameAndChangesNothing() throws Exception {
    AuthTestClient.register(mvc, "taken@example.com");
    String originalHash = mongo.findAll(User.class).getFirst().getPasswordHash();

    AuthTestClient.register(mvc, "TAKEN@example.com", "a different long password");

    assertThat(mongo.findAll(User.class)).hasSize(1);
    assertThat(mongo.findAll(User.class).getFirst().getPasswordHash()).isEqualTo(originalHash);
    assertThat(
            AuthTestClient.login(mvc, "taken@example.com", "a different long password").getStatus())
        .isEqualTo(401);
  }

  @Test
  void passwordsAreHashedWithArgon2id() throws Exception {
    AuthTestClient.register(mvc, "argon@example.com");
    assertThat(mongo.findAll(User.class).getFirst().getPasswordHash())
        .startsWith("{argon2}$argon2id$");
  }

  @Test
  void wrongPasswordAndUnknownEmailGiveTheSameError() throws Exception {
    AuthTestClient.register(mvc, "known@example.com");
    var wrongPassword = AuthTestClient.login(mvc, "known@example.com", "not the right password");
    var unknownEmail = AuthTestClient.login(mvc, "nobody@example.com", PASSWORD);

    for (var response : java.util.List.of(wrongPassword, unknownEmail)) {
      assertThat(response.getStatus()).isEqualTo(401);
      String body = response.getContentAsString();
      assertThat((String) JsonPath.read(body, "$.code")).isEqualTo("INVALID_CREDENTIALS");
      assertThat((String) JsonPath.read(body, "$.detail"))
          .isEqualTo("The email or password is incorrect.");
      assertThat(response.getHeader(HttpHeaders.SET_COOKIE)).isNull();
    }
  }

  @Test
  void disabledAccountsCannotLogInAndTheirTokensStopWorking() throws Exception {
    Session session = AuthTestClient.registerAndLogin(mvc, "disabled@example.com");
    User user = mongo.findAll(User.class).getFirst();
    user.setStatus(com.scenesense.users.UserStatus.DISABLED);
    mongo.save(user);

    assertThat(AuthTestClient.login(mvc, "disabled@example.com", PASSWORD).getStatus())
        .isEqualTo(401);
    mvc.perform(get("/api/v1/users/me").header(HttpHeaders.AUTHORIZATION, session.bearer()))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("TOKEN_INVALID"));
    assertThat(AuthTestClient.refresh(mvc, session.refreshToken()).getStatus()).isEqualTo(401);
  }

  @Test
  void refreshWithoutACookieIsRejected() throws Exception {
    var response = AuthTestClient.refresh(mvc, null);
    assertThat(response.getStatus()).isEqualTo(401);
    assertThat((String) JsonPath.read(response.getContentAsString(), "$.code"))
        .isEqualTo("TOKEN_INVALID");
  }

  @Test
  void registrationValidatesInput() throws Exception {
    mvc.perform(
            post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"email":"not-an-email","password":"short","displayName":""}
                    """))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
        .andExpect(jsonPath("$.details[?(@.field == 'email')]").exists())
        .andExpect(jsonPath("$.details[?(@.field == 'password')]").exists())
        .andExpect(jsonPath("$.details[?(@.field == 'displayName')]").exists());
  }

  @Test
  void registrationRejectsAPasswordEqualToTheEmail() throws Exception {
    mvc.perform(
            post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"email":"longname@example.com","password":"longname@example.com","displayName":"X"}
                    """))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.details[0].field").value("password"));
  }
}
