package com.scenesense.photography.intent;

import java.util.Collection;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** The configured intent profiles. Exactly one is the default, and it must be BALANCED (§4). */
public final class IntentCatalog {

  private final Map<CreativeIntent, IntentProfile> profiles;
  private final IntentProfile defaultProfile;

  public IntentCatalog(Collection<IntentProfile> loaded) {
    Map<CreativeIntent, IntentProfile> byId = new EnumMap<>(CreativeIntent.class);
    for (IntentProfile profile : loaded) {
      if (byId.put(profile.intentId(), profile) != null) {
        throw new IllegalStateException("Intent " + profile.intentId() + " is configured twice");
      }
    }
    List<IntentProfile> defaults = byId.values().stream().filter(IntentProfile::isDefault).toList();
    if (defaults.size() != 1 || defaults.getFirst().intentId() != CreativeIntent.BALANCED) {
      throw new IllegalStateException(
          "Exactly one default intent is required, and it must be BALANCED");
    }
    this.profiles = Map.copyOf(byId);
    this.defaultProfile = defaults.getFirst();
  }

  public IntentProfile get(CreativeIntent intent) {
    IntentProfile profile = profiles.get(intent);
    if (profile == null) {
      throw new UnconfiguredIntentException(intent);
    }
    return profile;
  }

  public IntentProfile defaultProfile() {
    return defaultProfile;
  }

  public boolean isConfigured(CreativeIntent intent) {
    return profiles.containsKey(intent);
  }

  public Collection<IntentProfile> all() {
    return profiles.values();
  }
}
