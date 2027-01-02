package com.bap.bank.account.internal.infrastructure;

import com.bap.bank.account.internal.domain.AccountStatus;
import com.bap.bank.account.internal.domain.BankAccountEntity;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BankAccountRepository extends JpaRepository<BankAccountEntity, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from BankAccountEntity b where b.id = :accountId")
    Optional<BankAccountEntity> findByIdForUpdate(@Param("accountId") Long accountId);

    @Query("select b.id from BankAccountEntity b where b.accountNumber = :accountNumber")
    Optional<Long> findIdByAccountNumber(@Param("accountNumber") String accountNumber);

    // Truy vấn theo cả mã tài khoản và chủ sở hữu để trả cùng một kết quả khi không có quyền xem.
    Optional<BankAccountEntity> findByIdAndCustomerId(Long accountId, Long customerId);

    List<BankAccountEntity> findByCustomerIdOrderByIdAsc(Long customerId);

    @Query("select b.id from BankAccountEntity b where b.customerId = :customerId order by b.id")
    List<Long> findIdsByCustomerId(@Param("customerId") Long customerId);

    @Query("""
            select b from BankAccountEntity b
            where (:status is null or b.status = :status)
                and (:accountNumber is null or b.accountNumber = :accountNumber)
            """)
    Page<BankAccountEntity> findAdminAccounts(@Param("status") AccountStatus status,
            @Param("accountNumber") String accountNumber, Pageable pageable);
}
