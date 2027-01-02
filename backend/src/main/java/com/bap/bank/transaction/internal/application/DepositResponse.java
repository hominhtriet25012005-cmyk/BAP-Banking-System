package com.bap.bank.transaction.internal.application;

import java.time.Instant;

public record DepositResponse(Long transactionId, String referenceCode, String type, Long targetAccountId,
        String amount, String currency, String targetBalanceAfter, Instant createdAt) {
}
