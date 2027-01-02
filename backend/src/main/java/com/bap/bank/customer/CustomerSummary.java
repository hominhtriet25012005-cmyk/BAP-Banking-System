package com.bap.bank.customer;

import java.time.Instant;

// Chia sẻ hồ sơ và thông tin liên hệ giữa các mô-đun qua kiểu dữ liệu riêng, giữ thực thể JPA trong mô-đun Customer.
public record CustomerSummary(Long customerId, Long userId, String email, String fullName, String phoneNumber,
        Instant createdAt, Instant updatedAt) {
}
