package dev.gardenui.api;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class GardenUiApplication {

  public static void main(String[] args) {
    SpringApplication.run(GardenUiApplication.class, args);
  }
}
