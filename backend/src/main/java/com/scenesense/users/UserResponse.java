package com.scenesense.users;

import java.time.Instant;
import java.util.List;

/** The public representation of a user. Never contains the password hash or internal state. */
public record UserResponse(
    String id,
    String email,
    String displayName,
    List<Role> roles,
    UserPreferences preferences,
    Instant createdAt) {

  public static UserResponse from(User user) {
    return new UserResponse(
        user.getId(),
        user.getEmail(),
        user.getDisplayName(),
        user.getRoles().stream().sorted().toList(),
        user.getPreferences(),
        user.getCreatedAt());
  }
}
