package com.bap.bank.account;

import java.time.Instant;

public record AccountSummary(Long accountId, Long customerId, String accountNumber, String currency, String status,
        String balance, Instant createdAt, Instant updatedAt) {
}
