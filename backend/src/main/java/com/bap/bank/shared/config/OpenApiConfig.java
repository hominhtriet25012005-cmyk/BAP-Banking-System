package com.bap.bank.shared.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class OpenApiConfig {

    @Bean
    OpenAPI bapOpenApi() {
        // Đưa thông báo ngân hàng mô phỏng vào đặc tả OpenAPI xuất ra và Swagger UI.
        return new OpenAPI().info(new Info()
                .title("BAP Bank API")
                .version("v1")
                .description("Simulated digital banking API for research and learning."));
    }
}
