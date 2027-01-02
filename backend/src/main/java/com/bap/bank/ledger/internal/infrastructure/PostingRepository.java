package com.bap.bank.ledger.internal.infrastructure;

import com.bap.bank.ledger.internal.domain.PostingEntity;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface PostingRepository extends JpaRepository<PostingEntity, Long> {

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
