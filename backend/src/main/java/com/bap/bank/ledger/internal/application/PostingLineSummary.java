package com.bap.bank.ledger.internal.application;

import java.time.Instant;

public record PostingLineSummary(Long postingId, int lineNo, Long ledgerAccountId, String ledgerAccountCode,
        String accountType, String side, String amount, Instant createdAt) {
}
