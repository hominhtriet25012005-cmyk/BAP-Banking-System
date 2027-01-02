package com.bap.bank.ledger.internal.application;

import java.time.Instant;
import java.util.List;

public record JournalDetail(Long journalId, Long businessTxId, String journalType, Long reversalOfJournalId,
        String description, Instant postedAt, List<PostingLineSummary> postings) {
}
