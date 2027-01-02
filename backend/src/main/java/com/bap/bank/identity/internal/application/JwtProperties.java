package com.bap.bank.identity.internal.application;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Dùng chung cấu hình khóa ký và các trường JWT từ môi trường cho việc cấp và xác thực token. */
@ConfigurationProperties("bap.security.jwt")
public record JwtProperties(String secret, String issuer, String audience, long ttlSeconds) {

    @Override
    public String toString() {
        return "JwtProperties[secret=<redacted>]";
    }
}
