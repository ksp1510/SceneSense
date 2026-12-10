package com.scenesense.support;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.http.Cookie;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;

/** Small helpers for driving the auth endpoints in tests. */
public final class AuthTestClient {

  public static final String COOKIE = "ss_rt";
  public static final String PASSWORD = "correct horse battery staple";

  private AuthTestClient() {}

  public static void register(MockMvc mvc, String email) throws Exception {
    register(mvc, email, PASSWORD);
  }

  public static void register(MockMvc mvc, String email, String password) throws Exception {
    mvc.perform(
            post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"email":"%s","password":"%s","displayName":"Test User"}
                    """
                        .formatted(email, password)))
        .andExpect(status().isAccepted());
  }

  public static MockHttpServletResponse login(MockMvc mvc, String email, String password)
      throws Exception {
    return mvc.perform(
            post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"email":"%s","password":"%s"}
                    """
                        .formatted(email, password)))
        .andReturn()
        .getResponse();
  }

  public static Session registerAndLogin(MockMvc mvc, String email) throws Exception {
    register(mvc, email);
    var response = login(mvc, email, PASSWORD);
    if (response.getStatus() != 200) {
      throw new AssertionError("Login failed: " + response.getContentAsString());
    }
    return Session.from(response);
  }

  public static MockHttpServletResponse refresh(MockMvc mvc, String refreshToken) throws Exception {
    var request = post("/api/v1/auth/refresh");
    if (refreshToken != null) {
      request.cookie(new Cookie(COOKIE, refreshToken));
    }
    return mvc.perform(request).andReturn().getResponse();
  }

  /** The refresh-token value set by a response, or null. */
  public static String refreshCookie(MockHttpServletResponse response) {
    for (String header : response.getHeaders(HttpHeaders.SET_COOKIE)) {
      if (header.startsWith(COOKIE + "=")) {
        return header.substring(COOKIE.length() + 1, header.indexOf(';'));
      }
    }
    return null;
  }

  public record Session(String accessToken, String refreshToken, String userId) {
    public static Session from(MockHttpServletResponse response) throws Exception {
      String body = response.getContentAsString();
      return new Session(
          JsonPath.read(body, "$.accessToken"),
          refreshCookie(response),
          JsonPath.read(body, "$.user.id"));
    }

    public String bearer() {
      return "Bearer " + accessToken;
    }
  }
}
