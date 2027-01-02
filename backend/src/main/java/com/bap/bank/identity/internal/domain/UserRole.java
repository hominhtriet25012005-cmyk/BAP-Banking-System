package com.bap.bank.identity.internal.domain;

/** Giữ giá trị vai trò trong cơ sở dữ liệu theo V1 và thêm tiền tố khi chuyển sang Spring Security. */
public enum UserRole {
    CUSTOMER,
    ADMIN;

    private static final String AUTHORITY_PREFIX = "ROLE_";

    public String authority() {
        return AUTHORITY_PREFIX + name();
    }

    public static UserRole fromClaim(String claim) {
        // Chấp nhận vai trò có hoặc không có tiền tố, rồi chuẩn hóa quyền thành dạng có đúng một tiền tố.
        return valueOf(claim.startsWith(AUTHORITY_PREFIX) ? claim.substring(AUTHORITY_PREFIX.length()) : claim);
    }
}
