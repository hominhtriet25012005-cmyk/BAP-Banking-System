package com.bap.bank.ledger.internal.infrastructure;

import com.bap.bank.ledger.internal.domain.LedgerAccountType;
import com.bap.bank.ledger.internal.domain.PostingEntity;
import com.bap.bank.ledger.internal.domain.PostingSide;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PostingRepository extends JpaRepository<PostingEntity, Long> {

    @Query("select p from PostingEntity p where p.journal.id = :journalId order by p.lineNumber asc")
    List<PostingEntity> findByJournalIdOrderByLineNoAsc(@Param("journalId") Long journalId);

    // Đọc mã và loại tài khoản cùng các dòng hạch toán để tránh một truy vấn riêng cho từng dòng.
    @Query("""
            select p.id as postingId, p.lineNumber as lineNo, p.ledgerAccountId as ledgerAccountId,
                   a.code as ledgerAccountCode, a.accountType as accountType, p.side as side,
                   p.amount as amount, p.createdAt as createdAt
            from PostingEntity p
            join LedgerAccountEntity a on a.id = p.ledgerAccountId
            where p.journal.id = :journalId
            order by p.lineNumber asc
            """)
    List<JournalPosting> findJournalPostings(@Param("journalId") Long journalId);

    interface JournalPosting {
        Long getPostingId();

        int getLineNo();

        Long getLedgerAccountId();

        String getLedgerAccountCode();

        LedgerAccountType getAccountType();

        PostingSide getSide();

        BigDecimal getAmount();

        Instant getCreatedAt();
    }

    // Gom bút toán tại cơ sở dữ liệu và giữ các tài khoản chưa có bút toán hoặc bản chiếu để đối soát.
    @Query(value = """
            SELECT a.id AS ledgerAccountId, a.code AS code, b.balance AS projectionBalance,
                   SUM(CASE WHEN p.side = 'CREDIT' THEN p.amount
                            WHEN p.side = 'DEBIT' THEN -p.amount ELSE 0 END) AS netCredits
            FROM ledger_account a
            LEFT JOIN balance_projection b ON b.ledger_account_id = a.id
            LEFT JOIN posting p ON p.ledger_account_id = a.id
            WHERE a.owner_type = 'CUSTOMER' OR a.code = 'SIMULATED_CASH'
            GROUP BY a.id, a.code, b.balance
            ORDER BY a.id
            """, nativeQuery = true)
    List<ReconciliationBalance> findReconciliationBalances();

    interface ReconciliationBalance {
        Long getLedgerAccountId();

        String getCode();

        BigDecimal getProjectionBalance();

        BigDecimal getNetCredits();
    }
}
