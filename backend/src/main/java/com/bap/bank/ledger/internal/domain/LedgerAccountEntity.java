package com.bap.bank.ledger.internal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Immutable
@Table(name = "ledger_account")
public class LedgerAccountEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 64)
    private String code;

    // Ép kiểu JDBC về VARCHAR vì V2 lưu enum bằng chuỗi có ràng buộc kiểm tra.
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "account_type", nullable = false, length = 32)
    private LedgerAccountType accountType;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "normal_balance", nullable = false, length = 16)
    private NormalBalance normalBalance;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "owner_type", nullable = false, length = 16)
    private LedgerOwnerType ownerType;

    // Chỉ lưu mã tham chiếu logic để Ledger giữ ranh giới với mô-đun Account.
    @Column(name = "bank_account_id", unique = true)
    private Long bankAccountId;

    @Column(nullable = false, length = 3)
    private String currency;

    @JdbcTypeCode(SqlTypes.TIMESTAMP)
    @Column(name = "created_at", nullable = false, columnDefinition = "DATETIME(6)")
    private Instant createdAt;

    protected LedgerAccountEntity() {
    }

    public LedgerAccountEntity(Long bankAccountId, Instant createdAt) {
        this.bankAccountId = bankAccountId;
        this.createdAt = createdAt;
        code = "CUST_ACC_" + bankAccountId;
        accountType = LedgerAccountType.LIABILITY;
        normalBalance = NormalBalance.CREDIT;
        ownerType = LedgerOwnerType.CUSTOMER;
        currency = "VND";
    }

    public Long getId() {
        return id;
    }

    public Long getBankAccountId() {
        return bankAccountId;
    }

    public LedgerAccountType getAccountType() {
        return accountType;
    }
}
