package com.scenesense.analysis;

/** A scene analysis that produced no valid facts. The message is for logs, never for clients. */
public class SceneAnalysisException extends RuntimeException {

  public enum Failure {
    /** No provider is configured (no API key). */
    NOT_CONFIGURED,
    /** The provider is unreachable, overloaded, out of quota, or rejected our credentials. */
    UNAVAILABLE,
    /** The provider took longer than the configured read timeout. */
    TIMEOUT,
    /** The model declined to describe the image. */
    REFUSED,
    /** The provider stopped before finishing (for example, the output-token limit). */
    INCOMPLETE,
    /** The provider rejected the request, or answered with output that isn't valid scene facts. */
    INVALID_OUTPUT
  }

  private final Failure failure;
  private final SceneAnalysisProvider.Call call;

  public SceneAnalysisException(Failure failure, String message, SceneAnalysisProvider.Call call) {
    this(failure, message, call, null);
  }

  public SceneAnalysisException(
      Failure failure, String message, SceneAnalysisProvider.Call call, Throwable cause) {
    super(message, cause);
    this.failure = failure;
    this.call = call;
  }

  public Failure failure() {
    return failure;
  }

  /** The call's usage when the provider answered; null when it never did. */
  public SceneAnalysisProvider.Call call() {
    return call;
  }
}
