package com.scenesense.users;

public record UserPreferences(ExperienceLevel experienceLevel, PreferredUnits preferredUnits) {

  public static UserPreferences defaults() {
    return new UserPreferences(ExperienceLevel.BEGINNER, PreferredUnits.METRIC);
  }
}
