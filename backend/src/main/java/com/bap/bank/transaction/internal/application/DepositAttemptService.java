package com.bap.bank.transaction.internal.application;

import com.bap.bank.account.AccountFacade;
import com.bap.bank.account.LockedAccount;
import com.bap.bank.audit.AuditEventCommand;
import com.bap.bank.audit.AuditFacade;
import com.bap.bank.audit.AuditOutcome;
import com.bap.bank.identity.AuthenticatedPrincipal;
import com.bap.bank.ledger.DepositPostingResult;
import com.bap.bank.ledger.LedgerFacade;
import com.bap.bank.ledger.PostDepositCommand;
import com.bap.bank.shared.error.BapDomainException;
import com.bap.bank.transaction.internal.domain.BankingTransactionEntity;
import com.bap.bank.transaction.internal.domain.IdempotencyRecordEntity;
import com.bap.bank.transaction.internal.domain.IdempotencyStatus;
import com.bap.bank.transaction.internal.infrastructure.BankingTransactionRepository;
import com.bap.bank.transaction.internal.infrastructure.IdempotencyRecordRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DepositAttemptService {

    private static final String OPERATION = "DEPOSIT";
    private static final int CREATED_STATUS = 201;

    private final IdempotencyRecordRepository idempotencyRecords;
    private final BankingTransactionRepository transactions;
    private final AccountFacade accounts;
    private final LedgerFacade ledger;
    private final AuditFacade audit;
    private final ObjectMapper objectMapper;

    public DepositAttemptService(IdempotencyRecordRepository idempotencyRecords,
            BankingTransactionRepository transactions, AccountFacade accounts, LedgerFacade ledger,
            AuditFacade audit, ObjectMapper objectMapper) {
        this.idempotencyRecords = idempotencyRecords;
        this.transactions = transactions;
        this.accounts = accounts;
        this.ledger = ledger;
        this.audit = audit;
        this.objectMapper = objectMapper;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, timeout = 2)
    public DepositResponse execute(AuthenticatedPrincipal admin, String requestIp, Long targetAccountId,
            BigDecimal amount, String description, String idempotencyKey, String requestHash) {
        // Ghi khóa ngay để MySQL phân xử yêu cầu trùng trước khi bất kỳ tài khoản nào bị khóa.
        IdempotencyRecordEntity claim = idempotencyRecords.saveAndFlush(new IdempotencyRecordEntity(
                admin.userId(), OPERATION, idempotencyKey, requestHash, currentDatabaseTime()));

        LockedAccount account = accounts.lockAccountForUpdate(targetAccountId);
        if (!"ACTIVE".equals(account.status())) {
            throw new BapDomainException(HttpStatus.UNPROCESSABLE_ENTITY, "ACCOUNT_FROZEN",
                    "The target account is not active.");
        }

        // Lấy mã giao dịch trước khi ghi sổ cái vì chứng từ tham chiếu mã này.
        BankingTransactionEntity transaction = transactions.saveAndFlush(BankingTransactionEntity.deposit(
                targetAccountId, amount, description, admin.userId(), currentDatabaseTime()));
        DepositPostingResult posting = ledger.postDeposit(
                new PostDepositCommand(transaction.getId(), targetAccountId, amount, description));

        // Ghi kiểm toán trong cùng giao dịch để lỗi kiểm toán hoàn tác cả bút toán và khóa chống trùng.
        audit.recordInCurrentTransaction(new AuditEventCommand(admin.userId(), admin.role(), "DEPOSIT_COMPLETED",
                "TRANSACTION", transaction.getId().toString(), AuditOutcome.SUCCESS, requestIp,
                Map.of("referenceCode", transaction.getReferenceCode(), "targetAccountId", targetAccountId,
                        "amount", amount.toPlainString(), "journalId", posting.journalId())));

        DepositResponse response = new DepositResponse(transaction.getId(), transaction.getReferenceCode(),
                OPERATION, targetAccountId, amount.toPlainString(), "VND",
                posting.targetBalanceAfter().toPlainString(), transaction.getCreatedAt());
        try {
            claim.complete(transaction.getId(), CREATED_STATUS, objectMapper.writeValueAsString(response),
                    currentDatabaseTime());
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Cannot serialize the deposit response.", exception);
        }
        return response;
    }

    // Dùng giao dịch đọc mới để thấy bản ghi đã commit sau khi lần ghi trùng khóa kết thúc.
    @Transactional(propagation = Propagation.REQUIRES_NEW, readOnly = true, timeout = 2)
    public DepositResponse replay(Long principalId, String idempotencyKey, String requestHash) {
        IdempotencyRecordEntity existing = idempotencyRecords
                .findByPrincipalIdAndOperationAndIdempotencyKey(principalId, OPERATION, idempotencyKey)
                .orElseThrow(() -> new IllegalStateException("The existing deposit claim was not found."));
        if (existing.getStatus() != IdempotencyStatus.COMPLETED) {
            throw new IllegalStateException("The existing deposit claim is incomplete.");
        }
        if (!existing.getExpiresAt().isAfter(Instant.now())) {
            throw new BapDomainException(HttpStatus.CONFLICT, "IDEMPOTENCY_KEY_EXPIRED",
                    "This Idempotency-Key has expired.");
        }
        if (!requestHash.equals(existing.getRequestHash())) {
            throw new BapDomainException(HttpStatus.CONFLICT, "IDEMPOTENCY_KEY_CONFLICT",
                    "This Idempotency-Key was already used for a different deposit request.");
        }
        try {
            return objectMapper.readValue(existing.getResponseBodyJson(), DepositResponse.class);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Cannot read the stored deposit response.", exception);
        }
    }

    private Instant currentDatabaseTime() {
        return Instant.now().truncatedTo(ChronoUnit.MICROS);
    }
}
