package com.bap.bank.audit.internal.domain;

import com.bap.bank.audit.AuditEventCommand;
import com.bap.bank.audit.AuditOutcome;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Ánh xạ nhật ký kiểm toán chỉ cho phép thêm bản ghi. Migration V4 và quyền của tài khoản ứng dụng bảo vệ dữ liệu tại MySQL. */
@Entity
@Immutable
@Table(name = "audit_log")
public class AuditLogEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Cho phép mã người thực hiện để trống khi chưa xác định được danh tính. Chỉ lưu mã để giữ ranh giới mô-đun.
    @Column(name = "actor_user_id")
    private Long actorUserId;

    @Column(name = "actor_role", length = 32)
    private String actorRole;

    @Column(nullable = false, length = 64)
    private String action;

    @Column(name = "target_type", length = 64)
    private String targetType;

    @Column(name = "target_id", length = 64)
    private String targetId;

    // V4 dùng VARCHAR có ràng buộc giá trị. Khai báo kiểu rõ ràng để Hibernate không chọn ENUM của MySQL.
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 32)
    private AuditOutcome outcome;

    @Column(name = "request_ip", length = 45)
    private String requestIp;

    // Lưu dữ liệu bổ sung có cấu trúc trong cột JSON của MySQL.
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "metadata_json")
    private Map<String, Object> metadata;

    // Cấu hình JDBC theo UTC để ánh xạ Instant vào cột DATETIME(6) của V4.
    @JdbcTypeCode(SqlTypes.TIMESTAMP)
    @Column(name = "occurred_at", nullable = false, columnDefinition = "DATETIME(6)")
    private Instant occurredAt;

    protected AuditLogEntity() {
    }

    public AuditLogEntity(AuditEventCommand command) {
        actorUserId = command.actorUserId();
        actorRole = command.actorRole();
        action = command.action();
        targetType = command.targetType();
        targetId = command.targetId();
        outcome = command.outcome();
        requestIp = command.requestIp();
        metadata = command.metadata();
        occurredAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
    }

    public Long getId() {
        return id;
    }

    public Long getActorUserId() {
        return actorUserId;
    }

    public String getActorRole() {
        return actorRole;
    }

    public String getAction() {
        return action;
    }

    public String getTargetType() {
        return targetType;
    }

    public String getTargetId() {
        return targetId;
    }

    public AuditOutcome getOutcome() {
        return outcome;
    }

    public String getRequestIp() {
        return requestIp;
    }

    public Map<String, Object> getMetadata() {
        return metadata;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }
}
