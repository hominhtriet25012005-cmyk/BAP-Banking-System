package com.bap.bank.transaction.internal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "banking_transaction")
public class BankingTransactionEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "reference_code", nullable = false, length = 36, unique = true)
    private String referenceCode;

    // V3 dùng VARCHAR kèm CHECK để giới hạn loại và trạng thái giao dịch.
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "tx_type", nullable = false, length = 32)
    private TransactionType type;

    @Column(name = "source_account_id")
    private Long sourceAccountId;

    @Column(name = "target_account_id")
    private Long targetAccountId;

    @Column(nullable = false, precision = 19, scale = 0)
    private BigDecimal amount;

    @Column(nullable = false, length = 3)
    private String currency;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 32)
    private TransactionStatus status;

    @Column(length = 255)
    private String description;

    @Column(name = "initiated_by_user_id", nullable = false)
    private Long initiatedByUserId;

    @Column(name = "reversed_transaction_id", unique = true)
    private Long reversedTransactionId;

    // Ánh xạ Instant vào DATETIME(6) theo múi giờ UTC của JDBC.
    @JdbcTypeCode(SqlTypes.TIMESTAMP)
    @Column(name = "created_at", nullable = false, columnDefinition = "DATETIME(6)")
    private Instant createdAt;

    protected BankingTransactionEntity() {
    }

    public static BankingTransactionEntity deposit(Long targetAccountId, BigDecimal amount, String description,
            Long adminUserId, Instant createdAt) {
        return completed(TransactionType.DEPOSIT, null, targetAccountId, amount, description, adminUserId,
                null, createdAt);
    }

    public static BankingTransactionEntity transfer(Long sourceAccountId, Long targetAccountId, BigDecimal amount,
            String description, Long initiatedByUserId, Instant createdAt) {
        return completed(TransactionType.TRANSFER, sourceAccountId, targetAccountId, amount, description,
                initiatedByUserId, null, createdAt);
    }

    public static BankingTransactionEntity reversal(Long sourceAccountId, Long targetAccountId, BigDecimal amount,
            String description, Long initiatedByUserId, Long reversedTransactionId, Instant createdAt) {
        return completed(TransactionType.REVERSAL, sourceAccountId, targetAccountId, amount, description,
                initiatedByUserId, reversedTransactionId, createdAt);
    }

    // Mọi giao dịch tài chính chỉ được lưu ở trạng thái hoàn tất và dùng VND.
    private static BankingTransactionEntity completed(TransactionType type, Long sourceAccountId, Long targetAccountId,
            BigDecimal amount, String description, Long initiatedByUserId, Long reversedTransactionId,
            Instant createdAt) {
        BankingTransactionEntity transaction = new BankingTransactionEntity();
        transaction.referenceCode = UUID.randomUUID().toString();
        transaction.type = type;
        transaction.sourceAccountId = sourceAccountId;
        transaction.targetAccountId = targetAccountId;
        transaction.amount = amount;
        transaction.currency = "VND";
        transaction.status = TransactionStatus.COMPLETED;
        transaction.description = description;
        transaction.initiatedByUserId = initiatedByUserId;
        transaction.reversedTransactionId = reversedTransactionId;
        transaction.createdAt = createdAt;
        return transaction;
    }

    public Long getId() {
        return id;
    }

    public String getReferenceCode() {
        return referenceCode;
    }

    public TransactionType getType() {
        return type;
    }

    public Long getSourceAccountId() {
        return sourceAccountId;
    }

    public Long getTargetAccountId() {
        return targetAccountId;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public String getCurrency() {
        return currency;
    }

    public TransactionStatus getStatus() {
        return status;
    }

    public String getDescription() {
        return description;
    }

    public Long getInitiatedByUserId() {
        return initiatedByUserId;
    }

    public Long getReversedTransactionId() {
        return reversedTransactionId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
