package com.bap.bank.transaction.internal.application;

import com.bap.bank.identity.AuthenticatedPrincipal;
import com.bap.bank.shared.error.BapDomainException;
import com.bap.bank.transaction.ReversalResponse;
import com.bap.bank.transaction.TransactionReversalFacade;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class ReversalService implements TransactionReversalFacade {

    private final IdempotencyKeyValidator keys;
    private final ReversalAttemptService attempts;
    private final TransactionAttemptSupport attemptSupport;

    public ReversalService(IdempotencyKeyValidator keys, ReversalAttemptService attempts,
            TransactionAttemptSupport attemptSupport) {
        this.keys = keys;
        this.attempts = attempts;
        this.attemptSupport = attemptSupport;
    }

    @Override
    public ReversalResponse reverseTransaction(AuthenticatedPrincipal admin, String requestIp,
            Long originalTransactionId, String reason, String idempotencyKey) {
        if (admin == null || !"ADMIN".equals(admin.role())) {
            throw new BapDomainException(HttpStatus.FORBIDDEN, "ACCESS_DENIED", "An administrator is required.");
        }
        if (originalTransactionId == null) {
            throw new BapDomainException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "Original transaction ID is required.");
        }
        String normalizedReason = keys.normalizeDescription(reason);
        if (normalizedReason == null || normalizedReason.isBlank() || reason.length() > 255) {
            throw new BapDomainException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "A non-blank reversal reason of at most 255 characters is required.");
        }
        keys.validate(idempotencyKey);
        String requestHash = keys.hashReversal(originalTransactionId, normalizedReason);

        // Mỗi lần ghi có giao dịch riêng để khóa chống trùng được giải phóng khi nghiệp vụ thất bại.
        return attemptSupport.execute(() -> attempts.execute(admin, requestIp, originalTransactionId,
                normalizedReason, idempotencyKey, requestHash), () -> attemptSupport.findReplay(admin.userId(),
                        ReversalAttemptService.OPERATION, idempotencyKey, requestHash, ReversalResponse.class));
    }
}
