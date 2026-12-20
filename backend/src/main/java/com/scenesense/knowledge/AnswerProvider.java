package com.scenesense.knowledge;

import com.scenesense.analysis.SceneAnalysisProvider.Call;
import java.util.List;

/**
 * Writes an answer to a photography question from guide passages only (PHASE-6-PLAN K8, step 6e).
 * The OpenAI implementation lives in {@code com.scenesense.ai}. The provider returns what the model
 * said, checked against the schema; {@link KnowledgeService} decides what is shown.
 */
public interface AnswerProvider {

  /** Passages are labelled P1, P2, … in the order given; at most {@link #MAX_PASSAGES}. */
  int MAX_PASSAGES = 6;

  int MAX_PARAGRAPHS = 4;
  int MAX_PARAGRAPH_LENGTH = 700;
  int MAX_CITATIONS = 3;

  /**
   * @param question the user's question, untrusted
   * @throws AnswerException when no valid answer could be obtained
   */
  Result answer(String question, List<Passage> passages);

  /** False when no provider is configured, so the service can say so before doing any work. */
  default boolean available() {
    return true;
  }

  record Passage(String guideTitle, String heading, String text) {}

  enum Status {
    ANSWERED,
    NOT_COVERED
  }

  /** A paragraph and the passages it relies on, as 1-based passage numbers. */
  record Paragraph(String text, List<Integer> passages) {}

  record Result(Status status, List<Paragraph> paragraphs, Call call) {}

  enum Failure {
    NOT_CONFIGURED,
    UNAVAILABLE,
    TIMEOUT,
    REFUSED,
    INCOMPLETE,
    INVALID_OUTPUT
  }

  class AnswerException extends RuntimeException {
    private final Failure failure;
    private final transient Call call;

    public AnswerException(Failure failure, String message, Call call) {
      this(failure, message, call, null);
    }

    public AnswerException(Failure failure, String message, Call call, Throwable cause) {
      super(message, cause);
      this.failure = failure;
      this.call = call;
    }

    public Failure failure() {
      return failure;
    }

    /** The provider call, when the provider answered; null otherwise. */
    public Call call() {
      return call;
    }
  }

  AnswerProvider NOT_CONFIGURED =
      new AnswerProvider() {
        @Override
        public Result answer(String question, List<Passage> passages) {
          throw new AnswerException(Failure.NOT_CONFIGURED, "Answers are not configured", null);
        }

        @Override
        public boolean available() {
          return false;
        }
      };
}
