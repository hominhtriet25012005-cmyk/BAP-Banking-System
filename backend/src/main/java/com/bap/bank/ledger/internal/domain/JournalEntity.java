package com.bap.bank.ledger.internal.domain;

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
import java.util.List;
import java.util.Objects;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Immutable
@Table(name = "journal")
public class JournalEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "business_tx_id", nullable = false, unique = true)
    private Long businessTxId;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "journal_type", nullable = false, length = 32)
    private JournalType journalType;

    @Column(name = "reversal_of_journal_id", unique = true)
    private Long reversalOfJournalId;

    @Column(length = 255)
    private String description;

    @JdbcTypeCode(SqlTypes.TIMESTAMP)
    @Column(name = "posted_at", nullable = false, columnDefinition = "DATETIME(6)")
    private Instant postedAt;

    protected JournalEntity() {
    }

    public JournalEntity(Long businessTxId, JournalType journalType, String description, Instant postedAt) {
        this(businessTxId, journalType, null, description, postedAt);
    }

    // Gắn chứng từ gốc khi tạo chứng từ đảo để cơ sở dữ liệu bảo đảm mỗi chứng từ chỉ được đảo một lần.
    public static JournalEntity reversal(Long businessTxId, Long originalJournalId, String description,
            Instant postedAt) {
        return new JournalEntity(businessTxId, JournalType.REVERSAL, Objects.requireNonNull(originalJournalId),
                description, postedAt);
    }

    private JournalEntity(Long businessTxId, JournalType journalType, Long reversalOfJournalId, String description,
            Instant postedAt) {
        this.businessTxId = businessTxId;
        this.journalType = journalType;
        this.reversalOfJournalId = reversalOfJournalId;
        this.description = description;
        this.postedAt = postedAt;
    }

    // Kiểm tra tổng Nợ và Có của các dòng thực tế trước khi lưu chứng từ bất biến.
    public void requireBalanced(List<PostingEntity> postings) {
        BigDecimal debits = sum(postings, PostingSide.DEBIT);
        BigDecimal credits = sum(postings, PostingSide.CREDIT);
        if (postings.size() < 2 || debits.compareTo(credits) != 0) {
            throw new IllegalStateException("A journal must contain at least two postings and balance.");
        }
    }

    private static BigDecimal sum(List<PostingEntity> postings, PostingSide side) {
        return postings.stream().filter(posting -> posting.getSide() == side)
                .map(PostingEntity::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public Long getId() {
        return id;
    }

    public Long getBusinessTxId() {
        return businessTxId;
    }

    public Long getReversalOfJournalId() {
        return reversalOfJournalId;
    }

    public String getDescription() {
        return description;
    }

    public Instant getPostedAt() {
        return postedAt;
    }

    public JournalType getJournalType() {
        return journalType;
    }
}
