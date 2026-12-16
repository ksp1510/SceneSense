package com.scenesense.analysis.scene;

/**
 * Versions of the prompt and schema that produce {@link SceneFacts}. Every stored analysis records
 * both, so results stay interpretable after either changes. Bump a version whenever its resource
 * file changes.
 */
public final class SceneFactsVersions {

  public static final String PROMPT = "scene-analysis.v1";
  public static final String SCHEMA = "scene-facts.v1";

  public static final String PROMPT_RESOURCE = "ai/" + PROMPT + ".md";
  public static final String SCHEMA_RESOURCE = "ai/" + SCHEMA + ".schema.json";

  private SceneFactsVersions() {}
}
