package com.bap.bank.transaction.internal.application;

import com.bap.bank.shared.error.BapDomainException;
import com.bap.bank.transaction.internal.domain.IdempotencyRecordEntity;
import com.bap.bank.transaction.internal.domain.IdempotencyStatus;
import com.bap.bank.transaction.internal.infrastructure.IdempotencyRecordRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

@Component
class TransactionAttemptSupport {

    private static final int MAX_ATTEMPTS = 3;
    private static final long RETRY_BUDGET_NANOS = Duration.ofSeconds(2).toNanos();
    private static final Pattern IDEMPOTENCY_CONSTRAINT = duplicateIndex("uk_idempotency_scope_key");
    private static final Pattern REVERSAL_CONSTRAINT = duplicateIndex("reversed_transaction_id");

    private final IdempotencyRecordRepository idempotencyRecords;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate replayTransaction;

    TransactionAttemptSupport(IdempotencyRecordRepository idempotencyRecords, ObjectMapper objectMapper,
            PlatformTransactionManager transactionManager) {
        this.idempotencyRecords = idempotencyRecords;
        this.objectMapper = objectMapper;
        this.replayTransaction = new TransactionTemplate(transactionManager);
        this.replayTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.replayTransaction.setReadOnly(true);
        this.replayTransaction.setTimeout(2);
    }

    IdempotencyRecordEntity claim(Long principalId, String operation, String key, String requestHash) {
        // Buộc MySQL phân xử khóa chống trùng trước khi lấy khóa tài khoản.
        return idempotencyRecords.saveAndFlush(
                new IdempotencyRecordEntity(principalId, operation, key, requestHash, currentDatabaseTime()));
    }

    void complete(IdempotencyRecordEntity claim, Long transactionId, Object response) {
        // Lưu phản hồi trong cùng giao dịch để lần phát lại trả đúng số dư ban đầu.
        try {
            claim.complete(transactionId, HttpStatus.CREATED.value(), objectMapper.writeValueAsString(response),
                    currentDatabaseTime());
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Cannot serialize the transaction response.", exception);
        }
    }

    <T> Optional<T> findReplay(Long principalId, String operation, String key, String requestHash,
            Class<T> responseType) {
        // Đọc trong giao dịch mới để thấy bản ghi đã commit sau lần ghi trùng khóa.
        return replayTransaction.execute(status -> idempotencyRecords
                .findByPrincipalIdAndOperationAndIdempotencyKey(principalId, operation, key)
                .filter(record -> record.getStatus() == IdempotencyStatus.COMPLETED)
                .map(record -> readReplay(record, requestHash, responseType)));
    }

    <T> T execute(Supplier<T> attempt, Supplier<Optional<T>> replay) {
        long deadline = System.nanoTime() + RETRY_BUDGET_NANOS;

        // Lần ghi chạy qua bean riêng để giao dịch lỗi đã hoàn tác trước khi phát lại hoặc thử lại.
        for (int attemptNumber = 1; ; attemptNumber++) {
            try {
                return attempt.get();
            } catch (RuntimeException exception) {
                switch (classifyFailure(exception)) {
                    case DUPLICATE_CLAIM -> {
                        return replay.get().orElseThrow(
                                () -> new IllegalStateException("The completed idempotency claim was not found."));
                    }
                    case DUPLICATE_REVERSAL -> throw alreadyReversed();
                    case RETRYABLE_LOCK -> {
                        if (attemptNumber == MAX_ATTEMPTS) {
                            throw transactionStatusUnknown();
                        }
                        waitBeforeRetry(attemptNumber, deadline);
                    }
                    case OTHER -> throw exception;
                }
            }
        }
    }

    static Instant currentDatabaseTime() {
        return Instant.now().truncatedTo(ChronoUnit.MICROS);
    }

    static BapDomainException alreadyReversed() {
        return new BapDomainException(HttpStatus.CONFLICT, "ALREADY_REVERSED",
                "The original transaction has already been reversed.");
    }

    private <T> T readReplay(IdempotencyRecordEntity record, String requestHash, Class<T> responseType) {
        if (!record.getExpiresAt().isAfter(Instant.now())) {
            throw new BapDomainException(HttpStatus.CONFLICT, "IDEMPOTENCY_KEY_EXPIRED",
                    "This Idempotency-Key has expired.");
        }
        if (!requestHash.equals(record.getRequestHash())) {
            throw new BapDomainException(HttpStatus.CONFLICT, "IDEMPOTENCY_KEY_CONFLICT",
                    "This Idempotency-Key was already used for a different request.");
        }
        try {
            return objectMapper.readValue(record.getResponseBodyJson(), responseType);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Cannot read the stored transaction response.", exception);
        }
    }

    private FailureKind classifyFailure(Throwable exception) {
        boolean duplicateKey = false;
        boolean idempotencyConstraint = false;
        boolean reversalConstraint = false;
        boolean retryableLock = false;
        // Đọc cả chuỗi JDBC vì Spring hoặc Hibernate có thể bọc mã lỗi và tên chỉ mục.
        for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
            idempotencyConstraint |= namesIndex(cause, IDEMPOTENCY_CONSTRAINT);
            reversalConstraint |= namesIndex(cause, REVERSAL_CONSTRAINT);
            if (cause instanceof SQLException sqlException) {
                for (SQLException sql = sqlException; sql != null; sql = sql.getNextException()) {
                    idempotencyConstraint |= namesIndex(sql, IDEMPOTENCY_CONSTRAINT);
                    reversalConstraint |= namesIndex(sql, REVERSAL_CONSTRAINT);
                    int code = sql.getErrorCode();
                    duplicateKey |= code == 1062;
                    retryableLock |= code == 1213 || code == 1205 || "40001".equals(sql.getSQLState());
                }
            }
        }
        if (duplicateKey && idempotencyConstraint) {
            return FailureKind.DUPLICATE_CLAIM;
        }
        // Hai khóa chống trùng khác nhau vẫn có thể cùng yêu cầu hoàn tác một giao dịch gốc.
        if (duplicateKey && reversalConstraint) {
            return FailureKind.DUPLICATE_REVERSAL;
        }
        return retryableLock ? FailureKind.RETRYABLE_LOCK : FailureKind.OTHER;
    }

    private static Pattern duplicateIndex(String name) {
        return Pattern.compile("\\bfor key ['`](?:[^'`]+\\.)?" + name + "['`]");
    }

    private boolean namesIndex(Throwable exception, Pattern index) {
        String message = exception.getMessage();
        return message != null && index.matcher(message).find();
    }

    private void waitBeforeRetry(int attemptNumber, long deadline) {
        // Dao động ±30% để các yêu cầu tranh chấp không quay lại lấy khóa cùng lúc.
        long baseMillis = attemptNumber == 1 ? 50 : 150;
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
                "The transaction could not be confirmed. Retry with the same Idempotency-Key.");
    }

    private enum FailureKind {
        DUPLICATE_CLAIM,
        DUPLICATE_REVERSAL,
        RETRYABLE_LOCK,
        OTHER
    }
}
