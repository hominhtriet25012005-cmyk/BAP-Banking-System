package com.bap.bank.transaction.internal.application;

import java.time.Instant;

public record TransactionSummary(Long transactionId, String referenceCode, String type, Long sourceAccountId,
        Long targetAccountId, String amount, String currency, String status, String description,
        Long initiatedByUserId, Long reversedTransactionId, Instant createdAt) {
}
