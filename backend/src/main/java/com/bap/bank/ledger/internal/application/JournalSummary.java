package com.bap.bank.ledger.internal.application;

import java.time.Instant;

public record JournalSummary(Long journalId, Long businessTxId, String journalType, Long reversalOfJournalId,
        String description, Instant postedAt) {
}
