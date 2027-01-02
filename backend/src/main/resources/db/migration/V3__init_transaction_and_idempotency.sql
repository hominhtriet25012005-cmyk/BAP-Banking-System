CREATE TABLE banking_transaction (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    reference_code VARCHAR(36) NOT NULL UNIQUE,
    tx_type VARCHAR(32) NOT NULL,
    source_account_id BIGINT NULL,
    target_account_id BIGINT NULL,
    amount DECIMAL(19,0) NOT NULL,
    currency VARCHAR(3) NOT NULL DEFAULT 'VND',
    status VARCHAR(32) NOT NULL,
    description VARCHAR(255) NULL,
    initiated_by_user_id BIGINT NOT NULL,
    reversed_transaction_id BIGINT NULL UNIQUE,
    created_at DATETIME(6) NOT NULL,
    CHECK (tx_type IN ('DEPOSIT', 'TRANSFER', 'REVERSAL')),
    CHECK (amount > 0),
    CHECK (currency = 'VND'),
    -- Failed financial operations roll back, leaving only completed transactions.
    CHECK (status IN ('COMPLETED')),
    CONSTRAINT fk_tx_reversed FOREIGN KEY (reversed_transaction_id) REFERENCES banking_transaction(id),
    -- Explicit NULL tests prevent SQL UNKNOWN from admitting invalid account combinations.
    CHECK (
        (tx_type = 'DEPOSIT'
            AND source_account_id IS NULL AND target_account_id IS NOT NULL AND reversed_transaction_id IS NULL)
        OR (tx_type = 'TRANSFER'
            AND source_account_id IS NOT NULL AND target_account_id IS NOT NULL
            AND source_account_id <> target_account_id AND reversed_transaction_id IS NULL)
        OR (tx_type = 'REVERSAL'
            AND source_account_id IS NOT NULL AND reversed_transaction_id IS NOT NULL
            AND (target_account_id IS NULL OR source_account_id <> target_account_id))
    ),
    INDEX idx_tx_source_created (source_account_id, created_at DESC),
    INDEX idx_tx_target_created (target_account_id, created_at DESC),
    INDEX idx_tx_created (created_at DESC)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE idempotency_record (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    principal_id BIGINT NOT NULL,
    operation VARCHAR(64) NOT NULL,
    -- Binary NO PAD collation preserves case and trailing spaces in caller-supplied keys.
    idempotency_key VARCHAR(128) COLLATE utf8mb4_0900_bin NOT NULL,
    request_hash VARCHAR(64) NOT NULL,
    status VARCHAR(32) NOT NULL,
    transaction_id BIGINT NULL,
    response_status INT NULL,
    response_body_json JSON NULL,
    created_at DATETIME(6) NOT NULL,
    completed_at DATETIME(6) NULL,
    expires_at DATETIME(6) NULL,
    CHECK (status IN ('IN_PROGRESS', 'COMPLETED')),
    UNIQUE KEY uk_idempotency_scope_key (principal_id, operation, idempotency_key),
    CONSTRAINT fk_idempotency_tx FOREIGN KEY (transaction_id) REFERENCES banking_transaction(id),
    -- A completed claim must carry a replayable response and its 24-hour retention timestamp.
    CHECK (
        (status = 'IN_PROGRESS' AND completed_at IS NULL AND expires_at IS NULL)
        OR (status = 'COMPLETED' AND transaction_id IS NOT NULL AND response_status IS NOT NULL
            AND response_body_json IS NOT NULL AND completed_at IS NOT NULL AND expires_at IS NOT NULL)
    ),
    INDEX idx_idempotency_expires_at (expires_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
