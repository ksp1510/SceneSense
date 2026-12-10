package com.scenesense;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class ScenesenseApiApplication {

  public static void main(String[] args) {
    SpringApplication.run(ScenesenseApiApplication.class, args);
  }
}
