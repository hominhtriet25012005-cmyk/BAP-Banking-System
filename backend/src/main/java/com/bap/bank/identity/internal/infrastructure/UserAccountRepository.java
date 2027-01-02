package com.bap.bank.identity.internal.infrastructure;

import com.bap.bank.identity.internal.domain.UserAccountEntity;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/** Giữ việc tra cứu thông tin đăng nhập trong Identity và dùng chỉ mục email của V1 khi đăng nhập. */
public interface UserAccountRepository extends JpaRepository<UserAccountEntity, Long> {

    Optional<UserAccountEntity> findByEmail(String email);

    boolean existsByEmail(String email);
}
