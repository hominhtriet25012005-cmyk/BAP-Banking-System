package com.bap.bank.audit.internal.application;

import java.time.Instant;
import java.util.Map;

public record AuditLogSummary(Long auditId, Long actorUserId, String actorRole, String action, String targetType,
        String targetId, String outcome, String requestIp, Map<String, Object> metadata, Instant occurredAt) {
}
