package com.bap.bank.identity.internal.application;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Chỉ bật khởi tạo tài khoản quản trị khi có cấu hình từ bên ngoài. */
@ConfigurationProperties("bap.security.default-admin")
public record DefaultAdminProperties(String email, String password) {

    @Override
    public String toString() {
        return "DefaultAdminProperties[credentials=<redacted>]";
    }
}
