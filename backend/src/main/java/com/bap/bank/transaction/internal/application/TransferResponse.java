package com.bap.bank.transaction.internal.application;

import java.time.Instant;

public record TransferResponse(Long transactionId, String referenceCode, String type, Long sourceAccountId,
        Long targetAccountId, String targetAccountNumber, String amount, String currency, String sourceBalanceAfter,
        Instant createdAt) {
}
