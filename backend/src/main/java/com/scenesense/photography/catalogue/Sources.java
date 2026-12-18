package com.scenesense.photography.catalogue;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Every group cites a listed source, and every listed source is cited (PHASE-4-PLAN §3.4). */
final class Sources {

  private Sources() {}

  static Map<String, SourceRef> check(
      String where, Map<String, SourceRef> sources, List<Cited> groups) {
    Check.require(sources != null && !sources.isEmpty(), where + "at least one source is required");
    Set<String> used = new HashSet<>();
    for (Cited group : groups) {
      Check.require(
          Check.present(group.source()) && sources.containsKey(group.source()),
          where + "cites a source that isn't listed: " + group.source());
      used.add(group.source());
    }
    for (var entry : sources.entrySet()) {
      Check.require(entry.getValue() != null, where + "source " + entry.getKey() + " is empty");
      Check.require(
          used.contains(entry.getKey()), where + "source " + entry.getKey() + " isn't cited");
    }
    return Map.copyOf(sources);
  }
}
