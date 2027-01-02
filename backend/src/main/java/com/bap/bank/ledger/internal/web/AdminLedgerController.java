package com.bap.bank.ledger.internal.web;

import com.bap.bank.ledger.internal.application.JournalDetail;
import com.bap.bank.ledger.internal.application.JournalSummary;
import com.bap.bank.ledger.internal.application.LedgerQueryService;
import com.bap.bank.ledger.internal.application.ReconciliationResponse;
import com.bap.bank.ledger.internal.domain.JournalType;
import com.bap.bank.shared.web.PageResponse;
import java.time.Instant;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/ledger")
public class AdminLedgerController {

    private final LedgerQueryService ledger;

    public AdminLedgerController(LedgerQueryService ledger) {
        this.ledger = ledger;
    }

    @GetMapping("/journals")
    public PageResponse<JournalSummary> listJournals(@RequestParam(required = false) JournalType type,
            @RequestParam(required = false) Instant from, @RequestParam(required = false) Instant to,
            @PageableDefault(size = 20) Pageable pageable) {
        // Dùng mã chứng từ để giữ thứ tự ổn định khi nhiều chứng từ có cùng thời điểm ghi sổ.
        Pageable boundedPage = PageRequest.of(pageable.getPageNumber(), Math.min(pageable.getPageSize(), 100),
                Sort.by(Sort.Direction.DESC, "postedAt", "id"));
        return ledger.listJournals(type, from, to, boundedPage);
    }

    @GetMapping("/journals/{journalId}")
    public JournalDetail getJournal(@PathVariable Long journalId) {
        return ledger.getJournal(journalId);
    }

    @GetMapping("/reconciliation")
    public ReconciliationResponse getReconciliation() {
        return ledger.getReconciliation();
    }
}
