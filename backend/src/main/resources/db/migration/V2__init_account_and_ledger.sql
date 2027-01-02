CREATE TABLE bank_account (
    -- Ordered IDs let Account acquire pessimistic locks in a consistent order.
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    customer_id BIGINT NOT NULL,
    account_number VARCHAR(20) NOT NULL UNIQUE,
    currency VARCHAR(3) NOT NULL DEFAULT 'VND',
    status VARCHAR(32) NOT NULL DEFAULT 'ACTIVE',
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    CHECK (currency = 'VND'),
    CHECK (status IN ('ACTIVE', 'FROZEN')),
    -- Customer ownership is a logical reference validated through the Customer facade.
    INDEX idx_bank_account_customer_id (customer_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE ledger_account (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    code VARCHAR(64) NOT NULL UNIQUE,
    account_type VARCHAR(32) NOT NULL,
    normal_balance VARCHAR(16) NOT NULL,
    owner_type VARCHAR(16) NOT NULL,
    -- Each customer bank account can map to one ledger account. System accounts have no bank account.
    bank_account_id BIGINT NULL UNIQUE,
    currency VARCHAR(3) NOT NULL DEFAULT 'VND',
    created_at DATETIME(6) NOT NULL,
    CHECK (account_type IN ('ASSET', 'LIABILITY')),
    CHECK (normal_balance IN ('DEBIT', 'CREDIT')),
    CHECK (owner_type IN ('SYSTEM', 'CUSTOMER')),
    CHECK (currency = 'VND')
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE journal (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    -- One journal per logical Transaction ID. The self-reference prevents repeated reversals.
    business_tx_id BIGINT NOT NULL UNIQUE,
    journal_type VARCHAR(32) NOT NULL,
    reversal_of_journal_id BIGINT NULL UNIQUE,
    description VARCHAR(255) NULL,
    posted_at DATETIME(6) NOT NULL,
    CHECK (journal_type IN ('DEPOSIT', 'TRANSFER', 'REVERSAL')),
    CONSTRAINT fk_journal_reversal FOREIGN KEY (reversal_of_journal_id) REFERENCES journal(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE posting (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    journal_id BIGINT NOT NULL,
    ledger_account_id BIGINT NOT NULL,
    line_no INT NOT NULL,
    side VARCHAR(16) NOT NULL,
    -- Store whole VND as a positive magnitude. The side determines the accounting direction.
    amount DECIMAL(19,0) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    CHECK (line_no >= 1),
    CHECK (side IN ('DEBIT', 'CREDIT')),
    CHECK (amount > 0),
    UNIQUE KEY uk_posting_journal_line (journal_id, line_no),
    CONSTRAINT fk_posting_journal FOREIGN KEY (journal_id) REFERENCES journal(id),
    CONSTRAINT fk_posting_ledger_account FOREIGN KEY (ledger_account_id) REFERENCES ledger_account(id),
    INDEX idx_posting_account_created (ledger_account_id, created_at DESC)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- Ledger updates this customer-only projection in the same transaction as the append-only postings.
CREATE TABLE balance_projection (
    ledger_account_id BIGINT PRIMARY KEY,
    balance DECIMAL(19,0) NOT NULL DEFAULT 0,
    updated_at DATETIME(6) NOT NULL,
    CHECK (balance >= 0),
    CONSTRAINT fk_balance_ledger_account FOREIGN KEY (ledger_account_id) REFERENCES ledger_account(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- Deposits debit the simulated cash asset. It has no balance projection to lock.
INSERT INTO ledger_account (code, account_type, normal_balance, owner_type, bank_account_id, currency, created_at)
VALUES ('SIMULATED_CASH', 'ASSET', 'DEBIT', 'SYSTEM', NULL, 'VND', UTC_TIMESTAMP(6));

-- Single-statement triggers protect posted data even for users with broader DML grants.
CREATE TRIGGER trg_journal_no_update BEFORE UPDATE ON journal FOR EACH ROW
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'journal is immutable';

CREATE TRIGGER trg_journal_no_delete BEFORE DELETE ON journal FOR EACH ROW
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'journal is immutable';

CREATE TRIGGER trg_posting_no_update BEFORE UPDATE ON posting FOR EACH ROW
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'posting is immutable';

CREATE TRIGGER trg_posting_no_delete BEFORE DELETE ON posting FOR EACH ROW
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'posting is immutable';
