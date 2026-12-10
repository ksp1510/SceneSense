package com.scenesense.auth;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.scenesense.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;

@TestPropertySource(properties = "scenesense.auth.registration-enabled=false")
class RegistrationDisabledIT extends IntegrationTest {

  @Test
  void registrationIsRefusedWhenDisabled() throws Exception {
    mvc.perform(
            post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"email":"a@example.com","password":"correct horse battery staple","displayName":"A"}
                    """))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("REGISTRATION_DISABLED"));
  }
}
