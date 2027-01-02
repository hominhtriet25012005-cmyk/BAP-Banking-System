package com.bap.bank.identity.internal.application;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/** Khởi tạo tài khoản quản trị theo cấu hình sau khi Flyway và JPA sẵn sàng. */
@Component
public class DefaultAdminBootstrap implements ApplicationRunner {

    private final DefaultAdminProperties properties;
    private final IdentityService identities;

    public DefaultAdminBootstrap(DefaultAdminProperties properties, IdentityService identities) {
        this.properties = properties;
        this.identities = identities;
    }

    @Override
    public void run(ApplicationArguments args) {
        // Chỉ tạo tài khoản quản trị mặc định khi cấu hình đầy đủ.
        if (StringUtils.hasText(properties.email()) && StringUtils.hasText(properties.password())) {
            identities.seedDefaultAdmin(properties.email(), properties.password());
        }
    }
}
