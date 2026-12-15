package com.mangavault;

import org.springframework.boot.*;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class Vault {
  public static void main(String[] args) {
    SpringApplication.run(Vault.class, args);
  }
}
