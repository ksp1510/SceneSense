package com.scenesense.auth;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
    @NotBlank(message = "Email is required.")
        @Email(message = "Enter a valid email address.")
        @Size(max = 254, message = "Email must be at most 254 characters.")
        String email,
    @NotBlank(message = "Password is required.")
        @Size(min = 12, max = 128, message = "Password must be 12 to 128 characters.")
        String password,
    @NotBlank(message = "Display name is required.")
        @Size(max = 60, message = "Display name must be at most 60 characters.")
        String displayName) {

  @Override
  public String toString() {
    return "RegisterRequest[email=" + email + ", displayName=" + displayName + "]";
  }
}
