package com.bap.bank.shared.config;

import java.util.Locale;
import java.util.regex.Pattern;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;

/** Validates both database targets before Spring creates a connection pool or runs Flyway. */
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
            // Hikari can override the generic URL, so validate that effective route as well.
            String poolUrl = environment.getProperty("spring.datasource.hikari.jdbc-url");
            if (poolUrl != null) {
                validateUrl(poolUrl);
            }
        }
    }

    public static void validateUrl(String url) {
        // Accept a single host and the fixed UTC options to rule out alternate database selectors.
        if (url == null || url.toLowerCase(Locale.ROOT).contains("bap_dev")
                || !TEST_DATABASE.matcher(url).matches()) {
            throw new IllegalStateException("The test profile requires a MySQL JDBC URL targeting bap_test with UTC options.");
        }
    }
}
