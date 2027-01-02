package com.bap.bank;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** The root package is the common discovery boundary for Spring Boot and Spring Modulith. */
@SpringBootApplication
public class BapBankingApplication {

    public static void main(String[] args) {
        SpringApplication.run(BapBankingApplication.class, args);
    }
}
