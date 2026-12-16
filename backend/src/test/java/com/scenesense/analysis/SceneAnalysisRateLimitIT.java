package com.scenesense.analysis;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.scenesense.analysis.SceneAnalysisProvider.Call;
import com.scenesense.support.AuthTestClient;
import com.scenesense.support.IntegrationTest;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@TestPropertySource(
    properties = {"scenesense.rate-limit.enabled=true", "scenesense.analysis.per-user.capacity=1"})
class SceneAnalysisRateLimitIT extends IntegrationTest {

  @MockitoBean SceneAnalysisProvider provider;

  @Test
  void eachUserHasTheirOwnAnalysisAllowance() throws Exception {
    when(provider.analyse(any(), any()))
        .thenReturn(
            new SceneAnalysisProvider.Result(
                SceneAnalysisIT.validFacts(),
                new Call("openai", "m", "r", 1, 1, Duration.ofMillis(1), 1, null)));
    var first = AuthTestClient.registerAndLogin(mvc, "first@example.com");
    var second = AuthTestClient.registerAndLogin(mvc, "second@example.com");

    mvc.perform(
            multipart("/api/v1/scene-analyses")
                .file(SceneAnalysisIT.jpeg())
                .header(HttpHeaders.AUTHORIZATION, first.bearer()))
        .andExpect(status().isCreated());
    mvc.perform(
            multipart("/api/v1/scene-analyses")
                .file(SceneAnalysisIT.jpeg())
                .header(HttpHeaders.AUTHORIZATION, first.bearer()))
        .andExpect(status().isTooManyRequests())
        .andExpect(jsonPath("$.code").value("RATE_LIMITED"))
        .andExpect(header().exists(HttpHeaders.RETRY_AFTER));
    mvc.perform(
            multipart("/api/v1/scene-analyses")
                .file(SceneAnalysisIT.jpeg())
                .header(HttpHeaders.AUTHORIZATION, second.bearer()))
        .andExpect(status().isCreated());

    verify(provider, times(2)).analyse(any(), any());
  }
}
