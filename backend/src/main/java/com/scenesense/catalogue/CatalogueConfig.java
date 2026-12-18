package com.scenesense.catalogue;

import com.scenesense.photography.catalogue.Catalogue;
import com.scenesense.photography.catalogue.CatalogueMapper;
import com.scenesense.photography.engine.PhotographyDataLoader;
import com.scenesense.photography.equipment.GenericEquipment;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Loads the catalogue at startup: an invalid entry stops the application. */
@Configuration(proxyBeanMethods = false)
public class CatalogueConfig {

  @Bean
  Catalogue catalogue(PhotographyDataLoader loader, CatalogueProperties properties) {
    return loader.catalogue(properties.index());
  }

  @Bean
  CatalogueMapper catalogueMapper(GenericEquipment generic) {
    return new CatalogueMapper(generic);
  }
}
