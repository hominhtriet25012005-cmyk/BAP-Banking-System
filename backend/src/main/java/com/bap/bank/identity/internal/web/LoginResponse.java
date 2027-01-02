package com.bap.bank.identity.internal.web;

import com.bap.bank.identity.AuthenticatedPrincipal;

/** Trả token truy cập, thời hạn và thông tin danh tính công khai cho hai cổng giao diện. */
public record LoginResponse(String accessToken, String tokenType, long expiresInSeconds,
        AuthenticatedPrincipal user) {
}
