package com.bap.bank.ledger.internal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Immutable
@Table(name = "posting")
public class PostingEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "journal_id", nullable = false)
    private JournalEntity journal;

    @Column(name = "ledger_account_id", nullable = false)
    private Long ledgerAccountId;

    @Column(name = "line_no", nullable = false)
    private int lineNumber;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 16)
    private PostingSide side;

    @Column(nullable = false, precision = 19, scale = 0)
    private BigDecimal amount;

    @JdbcTypeCode(SqlTypes.TIMESTAMP)
    @Column(name = "created_at", nullable = false, columnDefinition = "DATETIME(6)")
    private Instant createdAt;

    protected PostingEntity() {
    }

    public PostingEntity(JournalEntity journal, Long ledgerAccountId, int lineNumber, PostingSide side,
            BigDecimal amount, Instant createdAt) {
        this.journal = journal;
        this.ledgerAccountId = ledgerAccountId;
        this.lineNumber = lineNumber;
        this.side = side;
        this.amount = amount;
        this.createdAt = createdAt;
    }

    public Long getLedgerAccountId() {
        return ledgerAccountId;
    }

    public PostingSide getSide() {
        return side;
    }

    public BigDecimal getAmount() {
        return amount;
    }
}
