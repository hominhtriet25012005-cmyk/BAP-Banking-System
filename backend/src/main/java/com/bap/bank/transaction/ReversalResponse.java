package com.bap.bank.transaction;

import java.time.Instant;

/** Tài khoản đích và số dư đích để trống khi hoàn tác nạp tiền vì tiền được trả về quỹ mô phỏng. */
public record ReversalResponse(Long transactionId, String referenceCode, String type, Long reversedTransactionId,
        Long sourceAccountId, Long targetAccountId, String amount, String currency, String sourceBalanceAfter,
        String targetBalanceAfter, Instant createdAt) {
}
