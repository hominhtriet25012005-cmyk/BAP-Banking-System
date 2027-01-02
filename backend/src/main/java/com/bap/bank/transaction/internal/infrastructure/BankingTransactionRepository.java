package com.bap.bank.transaction.internal.infrastructure;

import com.bap.bank.transaction.internal.domain.BankingTransactionEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BankingTransactionRepository extends JpaRepository<BankingTransactionEntity, Long> {
}
