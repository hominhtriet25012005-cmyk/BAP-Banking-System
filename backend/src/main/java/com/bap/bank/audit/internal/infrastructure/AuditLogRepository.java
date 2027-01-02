package com.bap.bank.audit.internal.infrastructure;

import com.bap.bank.audit.internal.domain.AuditLogEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/** Giữ thao tác ghi và truy vấn nhật ký trong mô-đun Audit. */
public interface AuditLogRepository extends JpaRepository<AuditLogEntity, Long>,
        JpaSpecificationExecutor<AuditLogEntity> {
}
