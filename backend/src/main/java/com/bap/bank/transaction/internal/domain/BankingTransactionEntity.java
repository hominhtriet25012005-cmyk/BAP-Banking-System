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
        BankingTransactionEntity transaction = new BankingTransactionEntity();
        transaction.referenceCode = UUID.randomUUID().toString();
        transaction.type = TransactionType.DEPOSIT;
        transaction.targetAccountId = targetAccountId;
        transaction.amount = amount;
        transaction.currency = "VND";
        transaction.status = TransactionStatus.COMPLETED;
        transaction.description = description;
        transaction.initiatedByUserId = adminUserId;
        transaction.createdAt = createdAt;
        return transaction;
    }

    public Long getId() {
        return id;
    }

    public String getReferenceCode() {
        return referenceCode;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
