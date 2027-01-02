package com.bap.bank.ledger.internal.infrastructure;

import com.bap.bank.ledger.internal.domain.BalanceProjectionEntity;
import com.bap.bank.ledger.internal.domain.LedgerOwnerType;
import jakarta.persistence.LockModeType;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BalanceProjectionRepository extends JpaRepository<BalanceProjectionEntity, Long> {

    // Khóa đúng một hàng theo khóa chính để tuần tự hóa cập nhật số dư của tài khoản đích.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from BalanceProjectionEntity b where b.ledgerAccountId = :ledgerAccountId")
    Optional<BalanceProjectionEntity> findByLedgerAccountIdForUpdate(@Param("ledgerAccountId") Long ledgerAccountId);

    // Chỉ đọc dữ liệu vô hướng để không nạp bản chiếu có thể cần khóa sau đó vào bộ nhớ đệm JPA.
    @Query("""
            select a.bankAccountId as bankAccountId, b.balance as balance
            from LedgerAccountEntity a
            join BalanceProjectionEntity b on b.ledgerAccountId = a.id
            where a.ownerType = :ownerType and a.bankAccountId in :bankAccountIds
            """)
    List<AccountBalance> findCustomerBalances(@Param("bankAccountIds") Collection<Long> bankAccountIds,
            @Param("ownerType") LedgerOwnerType ownerType);

    interface AccountBalance {
        Long getBankAccountId();

        BigDecimal getBalance();
    }
}
