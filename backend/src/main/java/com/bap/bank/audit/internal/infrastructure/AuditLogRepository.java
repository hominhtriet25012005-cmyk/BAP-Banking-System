package com.bap.bank.audit.internal.infrastructure;

import com.bap.bank.audit.internal.domain.AuditLogEntity;
import org.springframework.data.jpa.repository.JpaRepository;

/** Giữ thao tác lưu nhật ký trong mô-đun Audit cho cả hai cách ghi. */
public interface AuditLogRepository extends JpaRepository<AuditLogEntity, Long> {
}
