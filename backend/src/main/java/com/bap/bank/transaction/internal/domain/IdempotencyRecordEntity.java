package com.bap.bank.transaction.internal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Duration;
import java.time.Instant;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "idempotency_record")
public class IdempotencyRecordEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "principal_id", nullable = false)
    private Long principalId;

    @Column(nullable = false, length = 64)
    private String operation;

    @Column(name = "idempotency_key", nullable = false, length = 128)
    private String idempotencyKey;

    @Column(name = "request_hash", nullable = false, length = 64)
    private String requestHash;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 32)
    private IdempotencyStatus status;

    @Column(name = "transaction_id")
    private Long transactionId;

    @Column(name = "response_status")
    private Integer responseStatus;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "response_body_json")
    private String responseBodyJson;

    @JdbcTypeCode(SqlTypes.TIMESTAMP)
    @Column(name = "created_at", nullable = false, columnDefinition = "DATETIME(6)")
    private Instant createdAt;

    @JdbcTypeCode(SqlTypes.TIMESTAMP)
    @Column(name = "completed_at", columnDefinition = "DATETIME(6)")
    private Instant completedAt;

    @JdbcTypeCode(SqlTypes.TIMESTAMP)
    @Column(name = "expires_at", columnDefinition = "DATETIME(6)")
    private Instant expiresAt;

    protected IdempotencyRecordEntity() {
    }

    public IdempotencyRecordEntity(Long principalId, String operation, String idempotencyKey, String requestHash,
            Instant createdAt) {
        this.principalId = principalId;
        this.operation = operation;
        this.idempotencyKey = idempotencyKey;
        this.requestHash = requestHash;
        this.createdAt = createdAt;
        this.status = IdempotencyStatus.IN_PROGRESS;
    }

    // Lưu phản hồi gốc cùng mốc hoàn tất để lần phát lại giữ nguyên số dư và hạn 24 giờ.
    public void complete(Long transactionId, int responseStatus, String responseBodyJson, Instant completedAt) {
        this.transactionId = transactionId;
        this.responseStatus = responseStatus;
        this.responseBodyJson = responseBodyJson;
        this.completedAt = completedAt;
        this.expiresAt = completedAt.plus(Duration.ofHours(24));
        this.status = IdempotencyStatus.COMPLETED;
    }

    public String getRequestHash() {
        return requestHash;
    }

    public IdempotencyStatus getStatus() {
        return status;
    }

    public String getResponseBodyJson() {
        return responseBodyJson;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }
}
