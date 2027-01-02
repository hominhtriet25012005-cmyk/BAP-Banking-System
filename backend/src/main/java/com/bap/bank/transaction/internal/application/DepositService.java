package com.bap.bank.transaction.internal.application;

import com.bap.bank.identity.AuthenticatedPrincipal;
import com.bap.bank.shared.error.BapDomainException;
import com.bap.bank.transaction.internal.domain.IdempotencyRecordEntity;
import com.bap.bank.transaction.internal.domain.IdempotencyStatus;
import com.bap.bank.transaction.internal.infrastructure.IdempotencyRecordRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class DepositService {

    private static final int MAX_ATTEMPTS = 3;
    private static final long RETRY_BUDGET_NANOS = Duration.ofSeconds(2).toNanos();
    private static final String OPERATION = "DEPOSIT";
    private static final Pattern IDEMPOTENCY_CONSTRAINT = Pattern.compile(
            "\\bfor key ['`](?:[^'`]+\\.)?uk_idempotency_scope_key['`]");

    private final VndAmountParser amounts;
    private final IdempotencyKeyValidator keys;
    private final DepositAttemptService attempts;
    private final IdempotencyRecordRepository idempotencyRecords;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate replayTransaction;

    public DepositService(VndAmountParser amounts, IdempotencyKeyValidator keys, DepositAttemptService attempts,
            IdempotencyRecordRepository idempotencyRecords, ObjectMapper objectMapper,
            PlatformTransactionManager transactionManager) {
        this.amounts = amounts;
        this.keys = keys;
        this.attempts = attempts;
        this.idempotencyRecords = idempotencyRecords;
        this.objectMapper = objectMapper;
        this.replayTransaction = new TransactionTemplate(transactionManager);
        this.replayTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.replayTransaction.setReadOnly(true);
        this.replayTransaction.setTimeout(2);
    }

    public DepositResponse deposit(AuthenticatedPrincipal admin, String requestIp, Long targetAccountId,
            String amount, String description, String idempotencyKey) {
        if (targetAccountId == null) {
            throw new BapDomainException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "Target account ID is required.");
        }
        BigDecimal parsedAmount = amounts.parse(amount);
        keys.validate(idempotencyKey);
        String normalizedDescription = keys.normalizeDescription(description);
        String requestHash = keys.hashDeposit(targetAccountId, parsedAmount, normalizedDescription);
        long deadline = System.nanoTime() + RETRY_BUDGET_NANOS;

        // Bean riêng hoàn tác lần ghi lỗi trước khi đọc lại hoặc thử ghi lần nữa.
        for (int attempt = 1; ; attempt++) {
            try {
                return attempts.execute(admin, requestIp, targetAccountId, parsedAmount, normalizedDescription,
                        idempotencyKey, requestHash);
            } catch (RuntimeException exception) {
                switch (classifyFailure(exception)) {
                    case DUPLICATE_CLAIM -> {
                        return replayTransaction.execute(status -> replay(admin.userId(), idempotencyKey, requestHash));
                    }
                    case RETRYABLE_LOCK -> {
                        if (attempt == MAX_ATTEMPTS) {
                            throw transactionStatusUnknown();
                        }
                        waitBeforeRetry(attempt, deadline);
                    }
                    case OTHER -> throw exception;
                }
            }
        }
    }

    private DepositResponse replay(Long principalId, String idempotencyKey, String requestHash) {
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

    private FailureKind classifyFailure(Throwable exception) {
        boolean duplicateKey = false;
        boolean idempotencyConstraint = false;
        boolean retryableLock = false;
        // Đọc cả chuỗi lỗi JDBC vì Spring và Hibernate có thể bọc lỗi gốc của MySQL.
        for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
            idempotencyConstraint |= namesIdempotencyConstraint(cause);
            if (cause instanceof SQLException sqlException) {
                for (SQLException sql = sqlException; sql != null; sql = sql.getNextException()) {
                    idempotencyConstraint |= namesIdempotencyConstraint(sql);
                    int errorCode = sql.getErrorCode();
                    duplicateKey |= errorCode == 1062 || (errorCode == 0 && "23000".equals(sql.getSQLState()));
                    retryableLock |= errorCode == 1213 || errorCode == 1205 || "40001".equals(sql.getSQLState());
                }
            }
        }
        if (duplicateKey && idempotencyConstraint) {
            return FailureKind.DUPLICATE_CLAIM;
        }
        return retryableLock ? FailureKind.RETRYABLE_LOCK : FailureKind.OTHER;
    }

    private boolean namesIdempotencyConstraint(Throwable exception) {
        String message = exception.getMessage();
        return message != null && IDEMPOTENCY_CONSTRAINT.matcher(message).find();
    }

    private void waitBeforeRetry(int attempt, long deadline) {
        // Thêm dao động ±30% để các yêu cầu tranh chấp không cùng quay lại lấy khóa.
        long baseMillis = attempt == 1 ? 50 : 150;
        long jitterRange = baseMillis * 30 / 100;
        long delayMillis = baseMillis + ThreadLocalRandom.current().nextLong(-jitterRange, jitterRange + 1);
        if (deadline - System.nanoTime() <= TimeUnit.MILLISECONDS.toNanos(delayMillis)) {
            throw transactionStatusUnknown();
        }
        try {
            TimeUnit.MILLISECONDS.sleep(delayMillis);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw transactionStatusUnknown();
        }
        if (deadline - System.nanoTime() <= 0) {
            throw transactionStatusUnknown();
        }
    }

    private BapDomainException transactionStatusUnknown() {
        return new BapDomainException(HttpStatus.SERVICE_UNAVAILABLE, "TRANSACTION_STATUS_UNKNOWN",
                "The deposit could not be confirmed. Retry with the same Idempotency-Key.");
    }

    private enum FailureKind {
        DUPLICATE_CLAIM,
        RETRYABLE_LOCK,
        OTHER
    }
}
