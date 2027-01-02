package com.bap.bank.ledger.internal.application;

import com.bap.bank.ledger.LedgerFacade;
import com.bap.bank.ledger.ReconciliationReport;
import com.bap.bank.ledger.internal.domain.JournalEntity;
import com.bap.bank.ledger.internal.domain.JournalType;
import com.bap.bank.ledger.internal.infrastructure.JournalRepository;
import com.bap.bank.ledger.internal.infrastructure.PostingRepository;
import com.bap.bank.shared.error.BapDomainException;
import com.bap.bank.shared.web.PageResponse;
import jakarta.persistence.criteria.Predicate;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class LedgerQueryService {

    private final JournalRepository journals;
    private final PostingRepository postings;
    private final LedgerFacade ledger;

    public LedgerQueryService(JournalRepository journals, PostingRepository postings, LedgerFacade ledger) {
        this.journals = journals;
        this.postings = postings;
        this.ledger = ledger;
    }

    public PageResponse<JournalSummary> listJournals(JournalType type, Instant from, Instant to, Pageable pageable) {
        if (from != null && to != null && from.isAfter(to)) {
            throw new BapDomainException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "From must not be after to.");
        }

        // Dùng chung bộ lọc ngày ghi sổ cho dữ liệu và tổng số chứng từ.
        Specification<JournalEntity> filters = (root, query, builder) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (type != null) {
                predicates.add(builder.equal(root.get("journalType"), type));
            }
            if (from != null) {
                predicates.add(builder.greaterThanOrEqualTo(root.get("postedAt"), from));
            }
            if (to != null) {
                predicates.add(builder.lessThanOrEqualTo(root.get("postedAt"), to));
            }
            return builder.and(predicates.toArray(Predicate[]::new));
        };

        Page<JournalSummary> page = journals.findAll(filters, pageable).map(LedgerQueryService::summarize);
        return new PageResponse<>(page.getContent(), page.getNumber(), page.getSize(),
                page.getTotalElements(), page.getTotalPages());
    }

    public JournalDetail getJournal(Long journalId) {
        JournalSummary journal = journals.findById(journalId).map(LedgerQueryService::summarize)
                .orElseThrow(() -> new BapDomainException(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND",
                        "Journal not found."));
        List<PostingLineSummary> lines = postings.findJournalPostings(journalId).stream()
                .map(LedgerQueryService::summarizePosting).toList();
        return new JournalDetail(journal.journalId(), journal.businessTxId(), journal.journalType(),
                journal.reversalOfJournalId(), journal.description(), journal.postedAt(), lines);
    }

    public ReconciliationResponse getReconciliation() {
        // Dùng đối soát hiện có để kiểm tra bút toán và số dư trong cùng một ảnh chụp dữ liệu.
        ReconciliationReport report = ledger.reconcileAllBalances();
        return new ReconciliationResponse(report.balanced(), report.simulatedCashBalance().toPlainString(),
                report.totalCustomerBalances().toPlainString(), report.discrepancies());
    }

    private static JournalSummary summarize(JournalEntity journal) {
        return new JournalSummary(journal.getId(), journal.getBusinessTxId(), journal.getJournalType().name(),
                journal.getReversalOfJournalId(), journal.getDescription(), journal.getPostedAt());
    }

    private static PostingLineSummary summarizePosting(PostingRepository.JournalPosting line) {
        return new PostingLineSummary(line.getPostingId(), line.getLineNo(), line.getLedgerAccountId(),
                line.getLedgerAccountCode(), line.getAccountType().name(), line.getSide().name(),
                line.getAmount().toPlainString(), line.getCreatedAt());
    }
}
