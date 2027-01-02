package com.bap.bank.ledger.internal.infrastructure;

import com.bap.bank.ledger.internal.domain.LedgerAccountEntity;
import com.bap.bank.ledger.internal.domain.LedgerOwnerType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LedgerAccountRepository extends JpaRepository<LedgerAccountEntity, Long> {

    Optional<LedgerAccountEntity> findByCode(String code);

    Optional<LedgerAccountEntity> findByBankAccountIdAndOwnerType(Long bankAccountId, LedgerOwnerType ownerType);
}
