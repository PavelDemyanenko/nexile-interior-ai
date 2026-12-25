package com.designgen;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.retry.annotation.EnableRetry;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication(scanBasePackages = "com.designgen")
@EntityScan(basePackages = {"com.designgen.domain.model", "com.designgen.billing.model"})
@EnableJpaRepositories(basePackages = {"com.designgen.domain.repository", "com.designgen.billing.repository"})
@EnableCaching
@EnableScheduling
@EnableRetry
public class DesignGeneratorApplication {

  public static void main(String[] args) {
    SpringApplication.run(DesignGeneratorApplication.class, args);
  }
}
