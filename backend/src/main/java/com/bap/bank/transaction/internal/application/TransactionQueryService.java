package com.bap.bank.transaction.internal.application;

import com.bap.bank.account.AccountFacade;
import com.bap.bank.customer.CustomerFacade;
import com.bap.bank.identity.AuthenticatedPrincipal;
import com.bap.bank.shared.error.BapDomainException;
import com.bap.bank.shared.web.PageResponse;
import com.bap.bank.transaction.internal.domain.BankingTransactionEntity;
import com.bap.bank.transaction.internal.domain.TransactionType;
import com.bap.bank.transaction.internal.infrastructure.BankingTransactionRepository;
import jakarta.persistence.criteria.Predicate;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class TransactionQueryService {

    private final BankingTransactionRepository transactions;
    private final CustomerFacade customers;
    private final AccountFacade accounts;

    public TransactionQueryService(BankingTransactionRepository transactions, CustomerFacade customers,
            AccountFacade accounts) {
        this.transactions = transactions;
        this.customers = customers;
        this.accounts = accounts;
    }

    public PageResponse<TransactionSummary> listTransactions(AuthenticatedPrincipal caller, Long accountId,
            String type, Instant from, Instant to, Pageable pageable) {
        TransactionType typeFilter = parseType(type);
        if (from != null && to != null && from.isAfter(to)) {
            throw new BapDomainException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "From must not be after to.");
        }

        Specification<BankingTransactionEntity> filters = filters(typeFilter, from, to);
        if (!isAdmin(caller)) {
            List<Long> ownedAccountIds = findOwnedAccountIds(caller);
            if (accountId != null && !ownedAccountIds.contains(accountId)) {
                throw new BapDomainException(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND", "Account not found.");
            }
            if (ownedAccountIds.isEmpty()) {
                return new PageResponse<>(List.of(), pageable.getPageNumber(), pageable.getPageSize(), 0, 0);
            }
            // Dùng cùng điều kiện sở hữu cho truy vấn dữ liệu và đếm để tránh lộ giao dịch ngoài phạm vi.
            List<Long> scopeIds = accountId == null ? ownedAccountIds : List.of(accountId);
            filters = filters.and(inAccountScope(scopeIds));
        } else if (accountId != null) {
            filters = filters.and(inAccountScope(List.of(accountId)));
        }

        Page<TransactionSummary> page = transactions.findAll(filters, pageable).map(TransactionQueryService::summarize);
        return new PageResponse<>(page.getContent(), page.getNumber(), page.getSize(),
                page.getTotalElements(), page.getTotalPages());
    }

    public TransactionSummary getTransaction(AuthenticatedPrincipal caller, Long transactionId) {
        if (isAdmin(caller)) {
            return transactions.findById(transactionId).map(TransactionQueryService::summarize)
                    .orElseThrow(TransactionQueryService::transactionNotFound);
        }

        List<Long> ownedAccountIds = findOwnedAccountIds(caller);
        if (ownedAccountIds.isEmpty()) {
            throw transactionNotFound();
        }
        // Ràng buộc mã giao dịch và tài khoản sở hữu trong cùng truy vấn để trả cùng lỗi 404.
        Specification<BankingTransactionEntity> matchingId =
                (root, query, builder) -> builder.equal(root.get("id"), transactionId);
        return transactions.findOne(matchingId.and(inAccountScope(ownedAccountIds)))
                .map(TransactionQueryService::summarize).orElseThrow(TransactionQueryService::transactionNotFound);
    }

    private List<Long> findOwnedAccountIds(AuthenticatedPrincipal caller) {
        if (!"CUSTOMER".equals(caller.role())) {
            throw new AccessDeniedException("Transaction history requires the CUSTOMER or ADMIN role.");
        }
        Long customerId = customers.findCustomerIdByUserId(caller.userId());
        return accounts.findAccountIdsByCustomerId(customerId);
    }

    private static boolean isAdmin(AuthenticatedPrincipal caller) {
        return "ADMIN".equals(caller.role());
    }

    private static Specification<BankingTransactionEntity> inAccountScope(List<Long> scopeIds) {
        return (root, query, builder) -> builder.or(
                root.get("sourceAccountId").in(scopeIds), root.get("targetAccountId").in(scopeIds));
    }

    private static Specification<BankingTransactionEntity> filters(TransactionType type, Instant from, Instant to) {
        return (root, query, builder) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (type != null) {
                predicates.add(builder.equal(root.get("type"), type));
            }
            if (from != null) {
                predicates.add(builder.greaterThanOrEqualTo(root.get("createdAt"), from));
            }
            if (to != null) {
                predicates.add(builder.lessThanOrEqualTo(root.get("createdAt"), to));
            }
            return builder.and(predicates.toArray(Predicate[]::new));
        };
    }

    private static TransactionType parseType(String type) {
        if (type == null || type.isBlank()) {
            return null;
        }
        try {
            return TransactionType.valueOf(type);
        } catch (IllegalArgumentException exception) {
            throw new BapDomainException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Invalid transaction type.");
        }
    }

    private static TransactionSummary summarize(BankingTransactionEntity transaction) {
        return new TransactionSummary(transaction.getId(), transaction.getReferenceCode(), transaction.getType().name(),
                transaction.getSourceAccountId(), transaction.getTargetAccountId(),
                transaction.getAmount().toPlainString(), transaction.getCurrency(), transaction.getStatus().name(),
                transaction.getDescription(), transaction.getInitiatedByUserId(),
                transaction.getReversedTransactionId(), transaction.getCreatedAt());
    }

    private static BapDomainException transactionNotFound() {
        return new BapDomainException(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND", "Transaction not found.");
    }
}
