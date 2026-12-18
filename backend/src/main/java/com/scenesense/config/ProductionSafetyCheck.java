package com.scenesense.config;

import com.scenesense.ai.OpenAiProperties;
import com.scenesense.auth.AuthProperties;
import com.scenesense.catalogue.CatalogueProperties;
import com.scenesense.common.web.WebProperties;
import com.scenesense.security.JwtProperties;
import java.util.ArrayList;
import java.util.List;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

/**
 * Stops startup in the {@code prod} profile when a development-only setting is active. Each setting
 * is also validated on its own; this check covers combinations that are valid locally but unsafe in
 * production.
 */
@Component
public class ProductionSafetyCheck implements InitializingBean {

  private final Environment environment;
  private final JwtProperties jwt;
  private final AuthProperties auth;
  private final WebProperties web;
  private final OpenAiProperties openAi;
  private final CatalogueProperties catalogue;

  public ProductionSafetyCheck(
      Environment environment,
      JwtProperties jwt,
      AuthProperties auth,
      WebProperties web,
      OpenAiProperties openAi,
      CatalogueProperties catalogue) {
    this.environment = environment;
    this.jwt = jwt;
    this.auth = auth;
    this.web = web;
    this.openAi = openAi;
    this.catalogue = catalogue;
  }

  @Override
  public void afterPropertiesSet() {
    if (!environment.acceptsProfiles(Profiles.of("prod"))) {
      return;
    }
    List<String> problems = new ArrayList<>();
    if (jwt.allowEphemeralKeys()) {
      problems.add("scenesense.jwt.allow-ephemeral-keys must be false");
    }
    if (!jwt.hasConfiguredKeys()) {
      problems.add("JWT_PRIVATE_KEY and JWT_PUBLIC_KEY must be set");
    }
    if (!auth.refreshCookie().secure()) {
      problems.add("scenesense.auth.refresh-cookie.secure must be true");
    }
    if (!web.hstsEnabled()) {
      problems.add("scenesense.web.hsts-enabled must be true");
    }
    if (!openAi.enabled()) {
      problems.add("OPENAI_API_KEY and OPENAI_MODEL must be set");
    }
    if (!"https".equals(openAi.baseUrl().getScheme())) {
      problems.add("OPENAI_BASE_URL must use https");
    }
    if (catalogue.showUnverified()) {
      problems.add("CATALOGUE_SHOW_UNVERIFIED must be false");
    }
    if (!problems.isEmpty()) {
      throw new IllegalStateException(
          "Unsafe production configuration: " + String.join("; ", problems));
    }
  }
}
