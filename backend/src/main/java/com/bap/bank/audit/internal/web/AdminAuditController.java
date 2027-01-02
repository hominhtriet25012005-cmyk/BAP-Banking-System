package com.bap.bank.audit.internal.web;

import com.bap.bank.audit.AuditOutcome;
import com.bap.bank.audit.internal.application.AuditLogSummary;
import com.bap.bank.audit.internal.application.AuditQueryService;
import com.bap.bank.shared.web.PageResponse;
import java.time.Instant;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/audit-logs")
public class AdminAuditController {

    private final AuditQueryService auditLogs;

    public AdminAuditController(AuditQueryService auditLogs) {
        this.auditLogs = auditLogs;
    }

    @GetMapping
    public PageResponse<AuditLogSummary> listAuditLogs(@RequestParam(required = false) String action,
            @RequestParam(required = false) AuditOutcome outcome, @RequestParam(required = false) Long actorUserId,
            @RequestParam(required = false) Instant from, @RequestParam(required = false) Instant to,
            @PageableDefault(size = 20) Pageable pageable) {
        // Dùng mã nhật ký để giữ thứ tự ổn định khi nhiều sự kiện xảy ra cùng thời điểm.
        Pageable boundedPage = PageRequest.of(pageable.getPageNumber(), Math.min(pageable.getPageSize(), 100),
                Sort.by(Sort.Direction.DESC, "occurredAt", "id"));
        return auditLogs.listAuditLogs(action, outcome, actorUserId, from, to, boundedPage);
    }
}
