package com.bap.bank.transaction.internal.web;

import com.bap.bank.identity.AuthenticatedPrincipal;
import com.bap.bank.shared.web.PageResponse;
import com.bap.bank.transaction.internal.application.TransactionQueryService;
import com.bap.bank.transaction.internal.application.TransactionSummary;
import java.time.Instant;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/transactions")
public class TransactionQueryController {

    private final TransactionQueryService transactions;

    public TransactionQueryController(TransactionQueryService transactions) {
        this.transactions = transactions;
    }

    @GetMapping
    public PageResponse<TransactionSummary> listTransactions(Authentication authentication,
            @RequestParam(required = false) Long accountId, @RequestParam(required = false) String type,
            @RequestParam(required = false) Instant from, @RequestParam(required = false) Instant to,
            @PageableDefault(size = 20) Pageable pageable) {
        // Dùng mã giao dịch để giữ thứ tự ổn định khi nhiều giao dịch có cùng thời điểm.
        Pageable boundedPage = PageRequest.of(pageable.getPageNumber(), Math.min(pageable.getPageSize(), 100),
                Sort.by(Sort.Direction.DESC, "createdAt", "id"));
        return transactions.listTransactions(AuthenticatedPrincipal.from(authentication), accountId, type, from, to,
                boundedPage);
    }

    @GetMapping("/{transactionId}")
    public TransactionSummary getTransaction(Authentication authentication, @PathVariable Long transactionId) {
        return transactions.getTransaction(AuthenticatedPrincipal.from(authentication), transactionId);
    }
}
