CREATE TABLE audit_log (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    -- Failed logins can have no known actor. Other actor IDs are logical Identity references.
    actor_user_id BIGINT NULL,
    actor_role VARCHAR(32) NULL,
    action VARCHAR(64) NOT NULL,
    target_type VARCHAR(64) NULL,
    target_id VARCHAR(64) NULL,
    outcome VARCHAR(32) NOT NULL,
    request_ip VARCHAR(45) NULL,
    metadata_json JSON NULL,
    occurred_at DATETIME(6) NOT NULL,
    CHECK (outcome IN ('SUCCESS', 'FAILURE', 'DENIED')),
    INDEX idx_audit_occurred (occurred_at DESC),
    INDEX idx_audit_actor (actor_user_id, occurred_at DESC),
    INDEX idx_audit_action (action, occurred_at DESC)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- Preserve the security and financial history even if a privileged user attempts to edit it.
CREATE TRIGGER trg_audit_log_no_update BEFORE UPDATE ON audit_log FOR EACH ROW
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'audit_log is immutable';

CREATE TRIGGER trg_audit_log_no_delete BEFORE DELETE ON audit_log FOR EACH ROW
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'audit_log is immutable';
