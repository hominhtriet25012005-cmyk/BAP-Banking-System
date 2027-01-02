package com.bap.bank.audit;

import java.util.Map;

/** Chứa mã tham chiếu logic và dữ liệu bổ sung do bên gọi cung cấp, có thể lưu an toàn. */
public record AuditEventCommand(Long actorUserId, String actorRole, String action, String targetType,
        String targetId, AuditOutcome outcome, String requestIp, Map<String, Object> metadata) {
}
