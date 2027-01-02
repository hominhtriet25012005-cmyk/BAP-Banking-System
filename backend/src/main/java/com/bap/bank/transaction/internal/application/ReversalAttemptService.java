package com.bap.bank.transaction.internal.application;

import com.bap.bank.account.AccountFacade;
import com.bap.bank.account.LockedAccount;
import com.bap.bank.audit.AuditEventCommand;
import com.bap.bank.audit.AuditFacade;
import com.bap.bank.audit.AuditOutcome;
import com.bap.bank.identity.AuthenticatedPrincipal;
import com.bap.bank.ledger.LedgerFacade;
import com.bap.bank.ledger.PostReversalCommand;
import com.bap.bank.ledger.ReversalPostingResult;
import com.bap.bank.shared.error.BapDomainException;
import com.bap.bank.transaction.ReversalResponse;
import com.bap.bank.transaction.internal.domain.BankingTransactionEntity;
import com.bap.bank.transaction.internal.domain.IdempotencyRecordEntity;
import com.bap.bank.transaction.internal.domain.TransactionType;
import com.bap.bank.transaction.internal.infrastructure.BankingTransactionRepository;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReversalAttemptService {

    static final String OPERATION = "REVERSAL";

    private final TransactionAttemptSupport attemptSupport;
    private final BankingTransactionRepository transactions;
    private final AccountFacade accounts;
    private final LedgerFacade ledger;
    private final AuditFacade audit;

    public ReversalAttemptService(TransactionAttemptSupport attemptSupport, BankingTransactionRepository transactions,
            AccountFacade accounts, LedgerFacade ledger, AuditFacade audit) {
        this.attemptSupport = attemptSupport;
        this.transactions = transactions;
        this.accounts = accounts;
        this.ledger = ledger;
        this.audit = audit;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, timeout = 2)
    public ReversalResponse execute(AuthenticatedPrincipal admin, String requestIp, Long originalTransactionId,
            String reason, String idempotencyKey, String requestHash) {
        IdempotencyRecordEntity claim = attemptSupport.claim(admin.userId(), OPERATION, idempotencyKey, requestHash);

        BankingTransactionEntity original = transactions.findById(originalTransactionId)
                .orElseThrow(() -> new BapDomainException(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND",
                        "Original transaction was not found."));
        if (original.getType() == TransactionType.REVERSAL) {
            throw new BapDomainException(HttpStatus.UNPROCESSABLE_ENTITY, "REVERSAL_NOT_ALLOWED",
                    "A reversal transaction cannot be reversed.");
        }
        if (transactions.existsByReversedTransactionId(originalTransactionId)) {
            throw TransactionAttemptSupport.alreadyReversed();
        }

        // Hoàn tác ghi nợ bên nhận ban đầu. Quỹ tiền mô phỏng không có tài khoản ngân hàng để khóa.
        Long sourceAccountId = original.getTargetAccountId();
        Long targetAccountId = original.getType() == TransactionType.DEPOSIT ? null : original.getSourceAccountId();
        List<LockedAccount> locked = targetAccountId == null
                ? List.of(accounts.lockAccountForUpdate(sourceAccountId))
                : accounts.lockAccountsForUpdateInOrder(sourceAccountId, targetAccountId);
        if (locked.stream().anyMatch(account -> !"ACTIVE".equals(account.status()))) {
            throw new BapDomainException(HttpStatus.UNPROCESSABLE_ENTITY, "ACCOUNT_FROZEN",
                    "All accounts involved in the reversal must be active.");
        }

        // Chỉ mục duy nhất chặn lần hoàn tác thứ hai nếu cả hai lần đọc ban đầu chưa thấy bản ghi.
        BankingTransactionEntity reversal = transactions.saveAndFlush(BankingTransactionEntity.reversal(
                sourceAccountId, targetAccountId, original.getAmount(), reason, admin.userId(),
                originalTransactionId, TransactionAttemptSupport.currentDatabaseTime()));
        ReversalPostingResult posting = ledger.postReversal(
                new PostReversalCommand(reversal.getId(), originalTransactionId, reason));

        String amount = original.getAmount().toPlainString();
        // Ghi mã giao dịch gốc và chứng từ hoàn tác để đối chiếu cùng bút toán đã lưu.
        audit.recordInCurrentTransaction(new AuditEventCommand(admin.userId(), admin.role(), "REVERSAL_COMPLETED",
                "TRANSACTION", reversal.getId().toString(), AuditOutcome.SUCCESS, requestIp,
                Map.of("referenceCode", reversal.getReferenceCode(), "reversedTransactionId", originalTransactionId,
                        "amount", amount, "journalId", posting.reversalJournalId(),
                        "originalJournalId", posting.originalJournalId())));

        String targetBalanceAfter = targetAccountId == null ? null : posting.targetBalanceAfter().toPlainString();
        ReversalResponse response = new ReversalResponse(reversal.getId(), reversal.getReferenceCode(), OPERATION,
                originalTransactionId, sourceAccountId, targetAccountId, amount, "VND",
                posting.sourceBalanceAfter().toPlainString(), targetBalanceAfter, reversal.getCreatedAt());
        attemptSupport.complete(claim, reversal.getId(), response);
        return response;
    }
}
