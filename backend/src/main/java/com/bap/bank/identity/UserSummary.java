package com.bap.bank.identity;

import java.time.Instant;

/** Cung cấp thông tin danh tính qua ranh giới mô-đun mà không lộ thông tin xác thực. */
public record UserSummary(Long userId, String email, String role, String status, Instant createdAt) {
}
