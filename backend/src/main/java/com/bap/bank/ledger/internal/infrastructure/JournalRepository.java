package com.bap.bank.ledger.internal.infrastructure;

import com.bap.bank.ledger.internal.domain.JournalEntity;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

public interface JournalRepository extends JpaRepository<JournalEntity, Long>, JpaSpecificationExecutor<JournalEntity> {

    Optional<JournalEntity> findByBusinessTxId(Long businessTxId);

    boolean existsByReversalOfJournalId(Long reversalOfJournalId);

    // Bắt đầu từ chứng từ để phát hiện cả chứng từ thiếu dòng hạch toán.
    @Query(value = """
            SELECT j.id
            FROM journal j
            LEFT JOIN posting p ON p.journal_id = j.id
            GROUP BY j.id
            HAVING COUNT(p.id) < 2
                OR SUM(CASE WHEN p.side = 'DEBIT' THEN p.amount ELSE 0 END)
                    <> SUM(CASE WHEN p.side = 'CREDIT' THEN p.amount ELSE 0 END)
            ORDER BY j.id
            """, nativeQuery = true)
    List<Long> findUnbalancedJournalIds();
}
