package com.scenesense.knowledge;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.scenesense.analysis.AiUsageRecord;
import com.scenesense.analysis.SceneAnalysisProvider.Call;
import com.scenesense.knowledge.AnswerProvider.AnswerException;
import com.scenesense.knowledge.AnswerProvider.Failure;
import com.scenesense.knowledge.AnswerProvider.Paragraph;
import com.scenesense.knowledge.AnswerProvider.Passage;
import com.scenesense.knowledge.AnswerProvider.Result;
import com.scenesense.support.AuthTestClient;
import com.scenesense.support.IntegrationTest;
import com.scenesense.users.User;
import com.scenesense.users.UserStatus;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.ResultActions;

/**
 * Ask SceneSense over the mock test guides, keyword retrieval only, with the answer provider mocked
 * (mock answers; nothing reaches OpenAI).
 */
class KnowledgeAskIT extends IntegrationTest {

  static final Call CALL =
      new Call(
          "openai",
          "test-model",
          "resp_1",
          900,
          150,
          Duration.ofMillis(700),
          1,
          new BigDecimal("0.003"));

  @MockitoBean AnswerProvider answers;
  @MockitoBean EmbeddingProvider embeddings;
  @Autowired KnowledgeIngestor ingestor;
  @Autowired KnowledgeIndex index;

  private AuthTestClient.Session session;

  @BeforeEach
  void setUp() throws Exception {
    session = AuthTestClient.registerAndLogin(mvc, "ask@example.com");
    when(embeddings.available()).thenReturn(false);
    when(answers.available()).thenReturn(true);
    ingestor.ingest();
    index.reload();
  }

  private ResultActions ask(String question) throws Exception {
    return mvc.perform(
        post("/api/v1/knowledge/ask")
            .header(HttpHeaders.AUTHORIZATION, session.bearer())
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"question\":" + json(question) + "}"));
  }

  private static String json(String s) {
    return s == null ? "null" : "\"" + s.replace("\"", "\\\"") + "\"";
  }

  @SuppressWarnings("unchecked")
  private List<Passage> passagesSent() {
    ArgumentCaptor<List<Passage>> captor = ArgumentCaptor.forClass(List.class);
    verify(answers).answer(anyString(), captor.capture());
    return captor.getValue();
  }

  @Test
  void requiresSignInAndAValidQuestion() throws Exception {
    mvc.perform(
            post("/api/v1/knowledge/ask")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"question\":\"aperture?\"}"))
        .andExpect(status().isUnauthorized());
    ask("hi")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.details[0].field").value("question"));
    ask(null).andExpect(status().isBadRequest());
    ask("a".repeat(301)).andExpect(status().isBadRequest());
    mvc.perform(
            post("/api/v1/knowledge/ask")
                .header(HttpHeaders.AUTHORIZATION, session.bearer())
                .contentType(MediaType.APPLICATION_JSON)
                .content("not json"))
        .andExpect(status().isBadRequest());
    verify(answers, never()).answer(anyString(), anyList());
  }

  @Test
  void answersFromThePassagesWithNumberedCitations() throws Exception {
    when(answers.answer(anyString(), anyList()))
        .thenAnswer(i -> {
          List<Passage> sent = i.getArgument(1);
          int blur = indexOf(sent, "Blurring the background");
          return new Result(
              AnswerProvider.Status.ANSWERED,
              List.of(
                  new Paragraph("Open the aperture and move closer.", List.of(blur)),
                  new Paragraph("Not supported by anything.", List.of()),
                  new Paragraph("The opening sets the light.", List.of(blur, 1))),
              CALL);
        });

    ask("  How do I   blur the background?  ")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.question").value("How do I blur the background?"))
        .andExpect(jsonPath("$.status").value("ANSWERED"))
        .andExpect(jsonPath("$.mode").value("KEYWORD_ONLY"))
        .andExpect(jsonPath("$.paragraphs.length()").value(2))
        .andExpect(jsonPath("$.paragraphs[0].citations", contains(1)))
        .andExpect(jsonPath("$.citations[0].number").value(1))
        .andExpect(jsonPath("$.citations[0].guideSlug").value("aperture"))
        .andExpect(jsonPath("$.citations[0].anchor").value("blurring-the-background"))
        .andExpect(jsonPath("$.citations[0].guideTitle").value("Aperture (test guide)"))
        .andExpect(jsonPath("$.citations[0].source.id").value("test-guides"));

    List<Passage> sent = passagesSent();
    assertThat(sent).hasSizeBetween(1, 5);
    assertThat(sent).anyMatch(p -> p.heading().equals("Blurring the background"));
    List<AiUsageRecord> usage = mongo.findAll(AiUsageRecord.class);
    assertThat(usage).hasSize(1);
    assertThat(usage.getFirst().operation()).isEqualTo(AiUsageRecord.Operation.KNOWLEDGE_ANSWER);
    assertThat(usage.getFirst().outcome()).isEqualTo(AiUsageRecord.Outcome.SUCCESS);
    assertThat(usage.getFirst().inputTokens()).isEqualTo(900);
    assertThat(usage.getFirst().estimatedCostUsd()).isEqualByComparingTo("0.003");
    assertThat(usage.getFirst().userId()).isEqualTo(session.userId());
    // The question is never stored.
    assertThat(mongo.getCollection("ai_usage").find().first().toJson()).doesNotContain("blur");
  }

  private static int indexOf(List<Passage> passages, String heading) {
    for (int i = 0; i < passages.size(); i++) {
      if (passages.get(i).heading().equals(heading)) {
        return i + 1;
      }
    }
    throw new AssertionError("Passage not sent: " + heading);
  }

  @Test
  void citingADraftSectionSaysSo() throws Exception {
    when(answers.answer(anyString(), anyList()))
        .thenAnswer(i -> {
          int n = indexOf(i.getArgument(1), "Freezing motion");
          return new Result(
              AnswerProvider.Status.ANSWERED,
              List.of(new Paragraph("A fast shutter speed stops motion.", List.of(n))),
              CALL);
        });
    ask("How do I freeze motion?")
        .andExpect(jsonPath("$.citations[0].status").value("DRAFT"))
        .andExpect(jsonPath("$.basedOnDrafts").value(true));
  }

  @Test
  void notCoveredWithoutCallingTheModelWhenNoPassageMatches() throws Exception {
    ask("zebra quokka marmalade")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("NOT_COVERED"))
        .andExpect(jsonPath("$.paragraphs").isEmpty())
        .andExpect(jsonPath("$.citations").isEmpty());
    verify(answers, never()).answer(anyString(), anyList());
    assertThat(mongo.findAll(AiUsageRecord.class)).isEmpty();
  }

  @Test
  void notCoveredWhenTheModelSaysSoOrCitesNothing() throws Exception {
    when(answers.answer(anyString(), anyList()))
        .thenReturn(new Result(AnswerProvider.Status.NOT_COVERED, List.of(), CALL))
        .thenReturn(
            new Result(
                AnswerProvider.Status.ANSWERED,
                List.of(new Paragraph("Uncited.", List.of()), new Paragraph("Bad.", List.of(9))),
                CALL));
    ask("What does aperture do to sharpness?").andExpect(jsonPath("$.status").value("NOT_COVERED"));
    ask("What does aperture do to sharpness?")
        .andExpect(jsonPath("$.status").value("NOT_COVERED"))
        .andExpect(jsonPath("$.paragraphs").isEmpty());
    assertThat(mongo.findAll(AiUsageRecord.class))
        .hasSize(2)
        .allMatch(u -> u.outcome() == AiUsageRecord.Outcome.SUCCESS);
  }

  @Test
  void failuresAreExplainedAndRecorded() throws Exception {
    when(answers.answer(anyString(), anyList()))
        .thenThrow(new AnswerException(Failure.TIMEOUT, "slow", null))
        .thenThrow(new AnswerException(Failure.REFUSED, "no", CALL))
        .thenThrow(new AnswerException(Failure.INVALID_OUTPUT, "bad", CALL))
        .thenThrow(new AnswerException(Failure.UNAVAILABLE, "down", null));
    ask("What is aperture?")
        .andExpect(status().isGatewayTimeout())
        .andExpect(jsonPath("$.code").value("ANSWER_TIMEOUT"));
    ask("What is aperture?")
        .andExpect(status().isUnprocessableContent())
        .andExpect(jsonPath("$.code").value("ANSWER_REFUSED"));
    ask("What is aperture?")
        .andExpect(status().isBadGateway())
        .andExpect(jsonPath("$.code").value("ANSWER_FAILED"));
    ask("What is aperture?")
        .andExpect(status().isServiceUnavailable())
        .andExpect(jsonPath("$.code").value("ANSWER_UNAVAILABLE"));
    assertThat(mongo.findAll(AiUsageRecord.class))
        .extracting(AiUsageRecord::outcome)
        .containsExactlyInAnyOrder(
            AiUsageRecord.Outcome.TIMEOUT,
            AiUsageRecord.Outcome.REFUSED,
            AiUsageRecord.Outcome.INVALID_OUTPUT,
            AiUsageRecord.Outcome.UNAVAILABLE);
  }

  @Test
  void aDisabledAccountCannotAsk() throws Exception {
    User user = mongo.findAll(User.class).getFirst();
    user.setStatus(UserStatus.DISABLED);
    mongo.save(user);
    ask("What is aperture?")
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("TOKEN_INVALID"));
    verify(answers, never()).answer(anyString(), anyList());
  }

  @Test
  void theQuestionIsNotKeptInTheQueryCache() throws Exception {
    when(embeddings.available()).thenReturn(true);
    when(embeddings.embed(anyList()))
        .thenAnswer(i ->
            new EmbeddingProvider.Result(
                ((List<?>) i.getArgument(0)).stream().map(t -> new double[] {1, 0}).toList(),
                "test",
                "test-embedding-model",
                10,
                null,
                Duration.ofMillis(5),
                1));
    when(embeddings.embedQuery(anyString()))
        .thenReturn(
            new EmbeddingProvider.Result(
                List.of(new double[] {1, 0}),
                "test",
                "test-embedding-model",
                5,
                null,
                Duration.ofMillis(5),
                1));
    ingestor.ingest();
    index.reload();
    when(answers.answer(anyString(), anyList()))
        .thenReturn(new Result(AnswerProvider.Status.NOT_COVERED, List.of(), CALL));
    ask("What is aperture?").andExpect(jsonPath("$.mode").value("SEMANTIC_AND_KEYWORD"));
    ask("What is aperture?");
    // Embedded each time: a cached question would be embedded once.
    verify(embeddings, org.mockito.Mockito.times(2)).embedQuery("What is aperture?");
  }

  @Test
  void unavailableWithoutAProvider() throws Exception {
    when(answers.available()).thenReturn(false);
    ask("What is aperture?")
        .andExpect(status().isServiceUnavailable())
        .andExpect(jsonPath("$.code").value("ANSWER_UNAVAILABLE"))
        .andExpect(
            jsonPath("$.detail")
                .value(org.hamcrest.Matchers.containsString("Searching the guides still works")));
    verify(answers, never()).answer(anyString(), anyList());
  }
}
