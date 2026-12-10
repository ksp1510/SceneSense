package com.scenesense.auth;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * @param registrationEnabled allow self-registration ({@code SCENESENSE_REGISTRATION_ENABLED})
 * @param refreshCookie the refresh-token cookie
 */
@Validated
@ConfigurationProperties("scenesense.auth")
public record AuthProperties(boolean registrationEnabled, @Valid @NotNull Cookie refreshCookie) {

  /**
   * @param name cookie name
   * @param secure send only over HTTPS. Required in production; may be off for http://localhost.
   */
  public record Cookie(@NotBlank String name, boolean secure) {}
}
