package com.bap.bank.transaction.internal.application;

import com.bap.bank.account.AccountFacade;
import com.bap.bank.account.LockedAccount;
import com.bap.bank.audit.AuditEventCommand;
import com.bap.bank.audit.AuditFacade;
import com.bap.bank.audit.AuditOutcome;
import com.bap.bank.customer.CustomerFacade;
import com.bap.bank.identity.AuthenticatedPrincipal;
import com.bap.bank.ledger.LedgerFacade;
import com.bap.bank.ledger.PostTransferCommand;
import com.bap.bank.ledger.TransferPostingResult;
import com.bap.bank.shared.error.BapDomainException;
import com.bap.bank.transaction.internal.domain.BankingTransactionEntity;
import com.bap.bank.transaction.internal.domain.IdempotencyRecordEntity;
import com.bap.bank.transaction.internal.infrastructure.BankingTransactionRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TransferAttemptService {

    static final String OPERATION = "TRANSFER";

    private final TransactionAttemptSupport attemptSupport;
    private final BankingTransactionRepository transactions;
    private final AccountFacade accounts;
    private final CustomerFacade customers;
    private final LedgerFacade ledger;
    private final AuditFacade audit;

    public TransferAttemptService(TransactionAttemptSupport attemptSupport, BankingTransactionRepository transactions,
            AccountFacade accounts, CustomerFacade customers, LedgerFacade ledger, AuditFacade audit) {
        this.attemptSupport = attemptSupport;
        this.transactions = transactions;
        this.accounts = accounts;
        this.customers = customers;
        this.ledger = ledger;
        this.audit = audit;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, timeout = 2)
    public TransferResponse execute(AuthenticatedPrincipal caller, String requestIp, Long sourceAccountId,
            Long targetAccountId, String canonicalTargetAccountNumber, BigDecimal amount, String description,
            String idempotencyKey, String requestHash) {
        IdempotencyRecordEntity claim = attemptSupport.claim(caller.userId(), OPERATION, idempotencyKey, requestHash);
        Long callerCustomerId = customers.findCustomerIdByUserId(caller.userId());

        // Mô-đun Account khóa theo mã tăng dần, sau đó giao dịch xác định lại vai trò nguồn và đích.
        List<LockedAccount> locked = accounts.lockAccountsForUpdateInOrder(sourceAccountId, targetAccountId);
        if (sourceAccountId.equals(targetAccountId)) {
            throw sameAccount();
        }
        boolean sourceLockedFirst = sourceAccountId.equals(locked.getFirst().accountId());
        LockedAccount source = sourceLockedFirst ? locked.getFirst() : locked.getLast();
        LockedAccount target = sourceLockedFirst ? locked.getLast() : locked.getFirst();

        // Kiểm tra lại dữ liệu đã khóa vì lần tra số tài khoản ban đầu không khóa bản ghi.
        if (!target.accountNumber().equals(canonicalTargetAccountNumber)) {
            throw targetNotFound();
        }
        if (!source.customerId().equals(callerCustomerId)) {
            throw new BapDomainException(HttpStatus.FORBIDDEN, "ACCESS_DENIED",
                    "The source account is not owned by the caller.");
        }
        if (!"ACTIVE".equals(source.status()) || !"ACTIVE".equals(target.status())) {
            throw new BapDomainException(HttpStatus.UNPROCESSABLE_ENTITY, "ACCOUNT_FROZEN",
                    "Both accounts must be active.");
        }

        // Lưu mã giao dịch trước để chứng từ sổ cái có thể tham chiếu.
        BankingTransactionEntity transaction = transactions.saveAndFlush(BankingTransactionEntity.transfer(
                sourceAccountId, targetAccountId, amount, description, caller.userId(),
                TransactionAttemptSupport.currentDatabaseTime()));
        TransferPostingResult posting = ledger.postTransfer(new PostTransferCommand(transaction.getId(),
                sourceAccountId, targetAccountId, amount, description));

        // Ghi kiểm toán bắt buộc cùng giao dịch để lỗi kiểm toán hoàn tác cả bút toán.
        audit.recordInCurrentTransaction(new AuditEventCommand(caller.userId(), caller.role(), "TRANSFER_COMPLETED",
                "TRANSACTION", transaction.getId().toString(), AuditOutcome.SUCCESS, requestIp,
                Map.of("referenceCode", transaction.getReferenceCode(), "sourceAccountId", sourceAccountId,
                        "targetAccountId", targetAccountId, "amount", amount.toPlainString(),
                        "journalId", posting.journalId())));

        TransferResponse response = new TransferResponse(transaction.getId(), transaction.getReferenceCode(),
                OPERATION, sourceAccountId, targetAccountId, target.accountNumber(), amount.toPlainString(), "VND",
                posting.sourceBalanceAfter().toPlainString(), transaction.getCreatedAt());
        attemptSupport.complete(claim, transaction.getId(), response);
        return response;
    }

    static BapDomainException sameAccount() {
        return new BapDomainException(HttpStatus.UNPROCESSABLE_ENTITY, "SAME_ACCOUNT_TRANSFER",
                "Source and target accounts must be different.");
    }

    static BapDomainException targetNotFound() {
        return new BapDomainException(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND", "Target account was not found.");
    }
}
