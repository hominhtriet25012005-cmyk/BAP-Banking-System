package com.bap.bank.ledger.internal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "balance_projection")
public class BalanceProjectionEntity {

    @Id
    @Column(name = "ledger_account_id")
    private Long ledgerAccountId;

    @Column(nullable = false, precision = 19, scale = 0)
    private BigDecimal balance;

    @JdbcTypeCode(SqlTypes.TIMESTAMP)
    @Column(name = "updated_at", nullable = false, columnDefinition = "DATETIME(6)")
    private Instant updatedAt;

    protected BalanceProjectionEntity() {
    }

    public BalanceProjectionEntity(Long ledgerAccountId, Instant createdAt) {
        this.ledgerAccountId = ledgerAccountId;
        balance = BigDecimal.ZERO;
        updatedAt = createdAt;
    }

    public BigDecimal getBalance() {
        return balance;
    }

    // Lưu số dư và thời điểm hạch toán cùng nhau để bản chiếu khớp với bút toán vừa ghi.
    public void updateBalance(BigDecimal balance, Instant postedAt) {
        this.balance = balance;
        updatedAt = postedAt;
    }
}
