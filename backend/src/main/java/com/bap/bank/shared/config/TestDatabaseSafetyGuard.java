package com.bap.bank.shared.config;

import java.util.Locale;
import java.util.regex.Pattern;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;

/** Kiểm tra đích kết nối của ứng dụng và Flyway trước khi Spring tạo nhóm kết nối hoặc chạy migration. */
public class TestDatabaseSafetyGuard implements ApplicationContextInitializer<ConfigurableApplicationContext> {

    private static final Pattern TEST_DATABASE = Pattern.compile(
            "jdbc:mysql://(?:[a-zA-Z0-9.-]+|\\[[a-fA-F0-9:]+\\])(?::[0-9]{1,5})?/bap_test"
                    + "\\?connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true&preserveInstants=true");

    @Override
    public void initialize(ConfigurableApplicationContext context) {
        Environment environment = context.getEnvironment();
        if (environment.acceptsProfiles(Profiles.of("test"))) {
            validateUrl(environment.getProperty("spring.datasource.url"));
            validateUrl(environment.getProperty("spring.flyway.url"));
            // Hikari có thể ghi đè URL chung, nên kiểm tra cả URL thực tế mà nhóm kết nối sử dụng.
            String poolUrl = environment.getProperty("spring.datasource.hikari.jdbc-url");
            if (poolUrl != null) {
                validateUrl(poolUrl);
            }
        }
    }

    public static void validateUrl(String url) {
        // Chỉ chấp nhận một máy chủ và bộ tùy chọn UTC cố định để tránh kết nối đến cơ sở dữ liệu khác.
        if (url == null || url.toLowerCase(Locale.ROOT).contains("bap_dev")
                || !TEST_DATABASE.matcher(url).matches()) {
            throw new IllegalStateException("The test profile requires a MySQL JDBC URL targeting bap_test with UTC options.");
        }
    }
}
