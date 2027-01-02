package com.bap.bank.audit.internal.application;

import com.bap.bank.audit.AuditOutcome;
import com.bap.bank.audit.internal.domain.AuditLogEntity;
import com.bap.bank.audit.internal.infrastructure.AuditLogRepository;
import com.bap.bank.shared.error.BapDomainException;
import com.bap.bank.shared.web.PageResponse;
import jakarta.persistence.criteria.Predicate;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class AuditQueryService {

    private final AuditLogRepository auditLogs;

    public AuditQueryService(AuditLogRepository auditLogs) {
        this.auditLogs = auditLogs;
    }

    public PageResponse<AuditLogSummary> listAuditLogs(String action, AuditOutcome outcome, Long actorUserId,
            Instant from, Instant to, Pageable pageable) {
        if (from != null && to != null && from.isAfter(to)) {
            throw new BapDomainException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "From must not be after to.");
        }

        // Chỉ lọc theo tham số đã cung cấp để vẫn đọc được sự kiện chưa xác định người thực hiện.
        Specification<AuditLogEntity> filters = (root, query, builder) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (action != null && !action.isBlank()) {
                predicates.add(builder.equal(root.get("action"), action));
            }
            if (outcome != null) {
                predicates.add(builder.equal(root.get("outcome"), outcome));
            }
            if (actorUserId != null) {
                predicates.add(builder.equal(root.get("actorUserId"), actorUserId));
            }
            if (from != null) {
                predicates.add(builder.greaterThanOrEqualTo(root.get("occurredAt"), from));
            }
            if (to != null) {
                predicates.add(builder.lessThanOrEqualTo(root.get("occurredAt"), to));
            }
            return builder.and(predicates.toArray(Predicate[]::new));
        };

        Page<AuditLogSummary> page = auditLogs.findAll(filters, pageable).map(AuditQueryService::summarize);
        return new PageResponse<>(page.getContent(), page.getNumber(), page.getSize(),
                page.getTotalElements(), page.getTotalPages());
    }

    private static AuditLogSummary summarize(AuditLogEntity log) {
        return new AuditLogSummary(log.getId(), log.getActorUserId(), log.getActorRole(), log.getAction(),
                log.getTargetType(), log.getTargetId(), log.getOutcome().name(), log.getRequestIp(),
                log.getMetadata(), log.getOccurredAt());
    }
}
