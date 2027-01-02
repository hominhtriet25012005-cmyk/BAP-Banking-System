package com.bap.bank.transaction.internal.infrastructure;

import com.bap.bank.transaction.internal.domain.IdempotencyRecordEntity;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface IdempotencyRecordRepository extends JpaRepository<IdempotencyRecordEntity, Long> {

    Optional<IdempotencyRecordEntity> findByPrincipalIdAndOperationAndIdempotencyKey(
            Long principalId, String operation, String idempotencyKey);
}
