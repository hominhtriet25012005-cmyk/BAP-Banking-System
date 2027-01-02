package com.bap.bank;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/** Gói gốc xác định phạm vi quét chung của Spring Boot và Spring Modulith. */
@SpringBootApplication
@ConfigurationPropertiesScan // Nạp cấu hình của các mô-đun cùng các thành phần ứng dụng.
public class BapBankingApplication {

    public static void main(String[] args) {
        SpringApplication.run(BapBankingApplication.class, args);
    }
}
