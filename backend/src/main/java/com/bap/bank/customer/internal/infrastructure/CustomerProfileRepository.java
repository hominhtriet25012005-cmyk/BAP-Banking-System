package com.bap.bank.customer.internal.infrastructure;

import com.bap.bank.customer.internal.domain.CustomerProfileEntity;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CustomerProfileRepository extends JpaRepository<CustomerProfileEntity, Long> {

    Optional<CustomerProfileEntity> findByUserId(Long userId);

    // Lọc theo tên trước khi phân trang để tổng số phản ánh toàn bộ hồ sơ khớp.
    Page<CustomerProfileEntity> findByFullNameContainingIgnoreCase(String fullName, Pageable pageable);
}
