package com.scenesense.photography;

import com.scenesense.photography.engine.PhotographyDataLoader;
import com.scenesense.photography.engine.PhotographyEngine;
import com.scenesense.photography.engine.PhotographyHeuristics;
import com.scenesense.photography.equipment.GenericEquipment;
import com.scenesense.photography.intent.IntentCatalog;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.json.JsonMapper;

/**
 * Wires the photography engine. The engine itself has no Spring dependency; loading its data here
 * means an invalid intent, heuristics or generic equipment file stops the application at startup.
 */
@Configuration(proxyBeanMethods = false)
public class PhotographyConfig {

  @Bean
  PhotographyDataLoader photographyDataLoader(JsonMapper mapper) {
    return new PhotographyDataLoader(mapper);
  }

  @Bean
  PhotographyHeuristics photographyHeuristics(PhotographyDataLoader loader) {
    return loader.heuristics();
  }

  @Bean
  IntentCatalog intentCatalog(PhotographyDataLoader loader) {
    return loader.intents();
  }

  @Bean
  GenericEquipment genericEquipment(PhotographyDataLoader loader) {
    return loader.genericEquipment();
  }

  @Bean
  PhotographyEngine photographyEngine(IntentCatalog intents, PhotographyHeuristics heuristics) {
    return new PhotographyEngine(intents, heuristics);
  }
}
