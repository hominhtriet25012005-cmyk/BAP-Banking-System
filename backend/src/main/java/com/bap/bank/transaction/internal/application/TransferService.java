package com.bap.bank.transaction.internal.application;

import com.bap.bank.account.AccountFacade;
import com.bap.bank.audit.AuditEventCommand;
import com.bap.bank.audit.AuditFacade;
import com.bap.bank.audit.AuditOutcome;
import com.bap.bank.identity.AuthenticatedPrincipal;
import com.bap.bank.shared.error.BapDomainException;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.function.Supplier;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class TransferService {

    private final VndAmountParser amounts;
    private final IdempotencyKeyValidator keys;
    private final AccountFacade accounts;
    private final TransferAttemptService attempts;
    private final TransactionAttemptSupport attemptSupport;
    private final AuditFacade audit;

    public TransferService(VndAmountParser amounts, IdempotencyKeyValidator keys, AccountFacade accounts,
            TransferAttemptService attempts, TransactionAttemptSupport attemptSupport, AuditFacade audit) {
        this.amounts = amounts;
        this.keys = keys;
        this.accounts = accounts;
        this.attempts = attempts;
        this.attemptSupport = attemptSupport;
        this.audit = audit;
    }

    public TransferResponse transfer(AuthenticatedPrincipal caller, String requestIp, Long sourceAccountId,
            String targetAccountNumber, String amount, String description, String idempotencyKey) {
        if (sourceAccountId == null) {
            throw new BapDomainException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Source account ID is required.");
        }
        String canonicalTargetAccountNumber = keys.canonicalizeAccountNumber(targetAccountNumber);
        BigDecimal parsedAmount = amounts.parse(amount);
        keys.validate(idempotencyKey);
        String normalizedDescription = keys.normalizeDescription(description);
        String requestHash = keys.hashTransfer(sourceAccountId, canonicalTargetAccountNumber, parsedAmount,
                normalizedDescription);

        Supplier<Optional<TransferResponse>> replay = () -> attemptSupport.findReplay(caller.userId(),
                TransferAttemptService.OPERATION, idempotencyKey, requestHash, TransferResponse.class);
        Long targetAccountId = accounts.findAccountIdByAccountNumberScalar(canonicalTargetAccountNumber).orElse(null);
        // Ưu tiên phản hồi đã lưu nếu tra cứu hiện tại không còn xác định được tài khoản đích hợp lệ.
        if (targetAccountId == null) {
            return replay.get().orElseThrow(TransferAttemptService::targetNotFound);
        }
        if (sourceAccountId.equals(targetAccountId)) {
            return replay.get().orElseThrow(TransferAttemptService::sameAccount);
        }
        try {
            return attemptSupport.execute(() -> attempts.execute(caller, requestIp, sourceAccountId, targetAccountId,
                    canonicalTargetAccountNumber, parsedAmount, normalizedDescription, idempotencyKey, requestHash),
                    replay);
        } catch (BapDomainException exception) {
            if (exception.getStatus() == HttpStatus.FORBIDDEN && "ACCESS_DENIED".equals(exception.getErrorCode())) {
                // Lần ghi đã hoàn tác, nên nhật ký từ chối được lưu độc lập với giao dịch chuyển tiền.
                audit.recordSecurityEvent(new AuditEventCommand(caller.userId(), caller.role(), "ACCESS_DENIED_403",
                        "ACCOUNT", sourceAccountId.toString(), AuditOutcome.DENIED, requestIp, null));
            }
            throw exception;
        }
    }
}
