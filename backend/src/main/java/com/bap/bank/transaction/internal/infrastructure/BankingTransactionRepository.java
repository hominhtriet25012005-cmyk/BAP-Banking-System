package com.bap.bank.transaction.internal.infrastructure;

import com.bap.bank.transaction.internal.domain.BankingTransactionEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface BankingTransactionRepository extends JpaRepository<BankingTransactionEntity, Long>,
        JpaSpecificationExecutor<BankingTransactionEntity> {
    boolean existsByReversedTransactionId(Long originalTransactionId);
}
