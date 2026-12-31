# 03 – Thiết kế Cơ sở Dữ liệu & ERD (Database Schema v1 – Release 1)

- **Trạng thái:** Approved (2026-12-31)
- **Ngày:** 2026-12-31
- **Hệ quản trị:** MySQL Community Server **9.2.0** (InnoDB, `utf8mb4`, `utf8mb4_0900_ai_ci`)
- **Migration:** Flyway (`classpath:db/migration`), Hibernate `ddl-auto: validate`

---

## 1. Quy ước Chung cho Schema Release 1

1. **Sở hữu bảng & Cấm FK xuyên module:** Mỗi module sở hữu tập bảng riêng. Chỉ dùng `FOREIGN KEY` **nội bộ trong cùng 1 module** (cụ thể bên trong `Ledger`). Mọi tham chiếu giữa các module khác nhau chỉ lưu cột ID logic + index và kiểm tra qua Public Facade trong cùng transaction.
2. **Khóa chính (Primary Key):** Dùng `BIGINT AUTO_INCREMENT` cho mọi bảng để tối ưu InnoDB clustered index, kích thước index gọn, và đảm bảo thứ tự khóa bi quan tăng dần (`bank_account.id`) xác định tuyệt đối.
3. **Tiền tệ VND:** Mọi cột số tiền đã ghi sổ dùng `DECIMAL(19,0) NOT NULL`, kèm `CHECK` constraint dương (`> 0`) hoặc không âm (`>= 0`).
4. **Thời gian (UTC) & Hibernate `validate`:**
   - Dùng `DATETIME(6) NOT NULL` lưu **UTC** (tránh giới hạn năm 2038 của `TIMESTAMP`).
   - Kết nối JDBC Connector/J bắt buộc cấu hình: `connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true&preserveInstants=true` kết hợp mapping Hibernate UTC (`hibernate.jdbc.time_zone=UTC`) và test trực tiếp cả giá trị SQL thô lẫn round-trip `Instant` với JVM chạy cả `UTC` lẫn `Asia/Ho_Chi_Minh`.
   - **Quy tắc tương thích Hibernate `ddl-auto: validate`:** Dùng `VARCHAR` (thay vì `CHAR`) cho mã tiền tệ (`VARCHAR(3)`), UUID (`VARCHAR(36)`), SHA-256 (`VARCHAR(64)`) và các cột enum (`VARCHAR(32)` + MySQL `CHECK` constraint, Java dùng `@Enumerated(EnumType.STRING)` để tránh lệch kiểu `ENUM` native của MySQL); các cột `JSON` map tường minh với `@JdbcTypeCode(SqlTypes.JSON)`.
5. **Tách biệt Database & Tài khoản DB:**
   - Local dev DB: `bap_dev`
   - Isolated test DB: `bap_test` (tuyệt đối không chạy integration test trên `bap_dev`)
   - Tài khoản migration: `bap_migrator` (chạy Flyway DDL)
   - Tài khoản runtime: `bap_app` (chỉ có `SELECT, INSERT` trên `journal`, `posting`, `audit_log`; không có quyền DDL).

---

## 2. Sơ đồ ERD Tổng thể (6 Module – 10 Bảng)

*(Nét liền = Foreign Key nội bộ trong cùng module `Ledger`; nét đứt = tham chiếu logic liên module, KHÔNG tạo FK trong MySQL).*

```mermaid
erDiagram
    user_account ||..o| customer_profile : "logical: user_id"
    customer_profile ||..o{ bank_account : "logical: customer_id"
    bank_account ||..|| ledger_account : "logical: bank_account_id"
    banking_transaction ||..o| journal : "logical: business_tx_id"
    idempotency_record }o--o| banking_transaction : "FK intra-tx: transaction_id"

    ledger_account ||--o| balance_projection : "FK intra-ledger"
    ledger_account ||--o{ posting : "FK intra-ledger"
    journal ||--|{ posting : "FK intra-ledger"
    journal |o--o| journal : "FK reversal_of_journal_id"

    user_account {
        bigint id PK
        varchar email UK
        varchar password_hash
        varchar role
        varchar status
        datetime6 created_at
    }

    customer_profile {
        bigint id PK
        bigint user_id UK
        varchar full_name
        varchar phone_number
        datetime6 created_at
        datetime6 updated_at
    }

    bank_account {
        bigint id PK
        bigint customer_id
        varchar account_number UK
        varchar currency
        varchar status
        datetime6 created_at
        datetime6 updated_at
    }

    banking_transaction {
        bigint id PK
        char36 reference_code UK
        varchar tx_type
        bigint source_account_id
        bigint target_account_id
        decimal19_0 amount
        varchar currency
        varchar status
        varchar description
        bigint initiated_by_user_id
        bigint reversed_transaction_id UK
        datetime6 created_at
    }

    idempotency_record {
        bigint id PK
        bigint principal_id
        varchar operation
        varchar idempotency_key
        char64 request_hash
        varchar status
        bigint transaction_id
        int response_status
        json response_body_json
        datetime6 created_at
        datetime6 completed_at
        datetime6 expires_at
    }

    ledger_account {
        bigint id PK
        varchar code UK
        varchar account_type
        varchar normal_balance
        varchar owner_type
        bigint bank_account_id UK
        varchar currency
        datetime6 created_at
    }

    journal {
        bigint id PK
        bigint business_tx_id UK
        varchar journal_type
        bigint reversal_of_journal_id UK
        varchar description
        datetime6 posted_at
    }

    posting {
        bigint id PK
        bigint journal_id FK
        bigint ledger_account_id FK
        int line_no
        varchar side
        decimal19_0 amount
        datetime6 created_at
    }

    balance_projection {
        bigint ledger_account_id PK
        decimal19_0 balance
        datetime6 updated_at
    }

    audit_log {
        bigint id PK
        bigint actor_user_id
        varchar actor_role
        varchar action
        varchar target_type
        varchar target_id
        varchar outcome
        varchar request_ip
        json metadata_json
        datetime6 occurred_at
    }
```

---

## 3. Chi tiết từng Bảng theo Module

### Module 1: `identity`
- **`user_account`**
  - `id BIGINT AUTO_INCREMENT PRIMARY KEY`
  - `email VARCHAR(191) NOT NULL UNIQUE`
  - `password_hash VARCHAR(255) NOT NULL` (BCrypt)
  - `role VARCHAR(32) NOT NULL` (`CHECK (role IN ('CUSTOMER', 'ADMIN'))`)
  - `status VARCHAR(32) NOT NULL DEFAULT 'ACTIVE'` (`CHECK (status IN ('ACTIVE', 'DISABLED'))`)
  - `created_at DATETIME(6) NOT NULL`
  - `updated_at DATETIME(6) NOT NULL`

### Module 2: `customer`
- **`customer_profile`**
  - `id BIGINT AUTO_INCREMENT PRIMARY KEY`
  - `user_id BIGINT NOT NULL UNIQUE` *(tham chiếu logic tới `user_account.id`, không FK)*
  - `full_name VARCHAR(150) NOT NULL`
  - `phone_number VARCHAR(20) NULL` *(dữ liệu mô phỏng)*
  - `created_at DATETIME(6) NOT NULL`
  - `updated_at DATETIME(6) NOT NULL`

### Module 3: `account`
- **`bank_account`**
  - `id BIGINT AUTO_INCREMENT PRIMARY KEY` *(dùng cho khóa bi quan theo thứ tự tăng dần)*
  - `customer_id BIGINT NOT NULL` *(tham chiếu logic tới `customer_profile.id`, không FK; đánh `INDEX idx_bank_account_customer_id`)*
  - `account_number VARCHAR(20) NOT NULL UNIQUE` *(ví dụ định dạng mô phỏng `BAP` + 10 chữ số)*
  - `currency VARCHAR(3) NOT NULL DEFAULT 'VND'` (`CHECK (currency = 'VND')`)
  - `status VARCHAR(32) NOT NULL DEFAULT 'ACTIVE'` (`CHECK (status IN ('ACTIVE', 'FROZEN'))`)
  - `created_at DATETIME(6) NOT NULL`
  - `updated_at DATETIME(6) NOT NULL`

### Module 4: `transaction`
- **`banking_transaction`**
  - `id BIGINT AUTO_INCREMENT PRIMARY KEY`
  - `reference_code VARCHAR(36) NOT NULL UNIQUE` *(UUIDv4 hiển thị cho người dùng/biên lai)*
  - `tx_type VARCHAR(32) NOT NULL` (`CHECK (tx_type IN ('DEPOSIT', 'TRANSFER', 'REVERSAL'))`)
  - `source_account_id BIGINT NULL` *(NULL khi `DEPOSIT`; NOT NULL khi `TRANSFER` và `REVERSAL`)*
  - `target_account_id BIGINT NULL` *(NOT NULL khi `DEPOSIT`/`TRANSFER`; với `REVERSAL` của `DEPOSIT` là `NULL`, với `REVERSAL` của `TRANSFER` là tài khoản gốc được hoàn tiền)*
  - `amount DECIMAL(19,0) NOT NULL` (`CHECK (amount > 0)`)
  - `currency VARCHAR(3) NOT NULL DEFAULT 'VND'` (`CHECK (currency = 'VND')`)
  - `status VARCHAR(32) NOT NULL` (`CHECK (status IN ('COMPLETED'))` — trong R1 giao dịch lỗi sẽ rollback, chỉ bản ghi thành công mới commit)
  - `description VARCHAR(255) NULL`
  - `initiated_by_user_id BIGINT NOT NULL`
  - `reversed_transaction_id BIGINT NULL UNIQUE` *(chỉ có khi `tx_type = 'REVERSAL'`, FK nội bộ tự tham chiếu `banking_transaction(id)`, chặn hoàn tác 2 lần ở tầng Transaction)*
  - `created_at DATETIME(6) NOT NULL`
  - Constraints & Indexes:
    - `CONSTRAINT fk_tx_reversed FOREIGN KEY (reversed_transaction_id) REFERENCES banking_transaction(id)`
    - `CHECK` tổ hợp hợp lệ dùng `IS NULL`/`IS NOT NULL` tường minh:
      - `DEPOSIT`: `source_account_id IS NULL AND target_account_id IS NOT NULL AND reversed_transaction_id IS NULL`
      - `TRANSFER`: `source_account_id IS NOT NULL AND target_account_id IS NOT NULL AND source_account_id <> target_account_id AND reversed_transaction_id IS NULL`
      - `REVERSAL`: `source_account_id IS NOT NULL AND reversed_transaction_id IS NOT NULL AND (target_account_id IS NULL OR source_account_id <> target_account_id)`
    - `idx_tx_source_created (source_account_id, created_at DESC)`, `idx_tx_target_created (target_account_id, created_at DESC)`, `idx_tx_created (created_at DESC)`.

- **`idempotency_record`**
  - `id BIGINT AUTO_INCREMENT PRIMARY KEY`
  - `principal_id BIGINT NOT NULL`
  - `operation VARCHAR(64) NOT NULL` *(ví dụ `'DEPOSIT'`, `'TRANSFER'`, `'REVERSAL'`)*
  - `idempotency_key VARCHAR(128) COLLATE utf8mb4_0900_bin NOT NULL` *(so sánh phân biệt hoa thường, `NO PAD`)*
  - `request_hash VARCHAR(64) NOT NULL` *(SHA-256 hex của payload HTTP đã canonicalize)*
  - `status VARCHAR(32) NOT NULL` (`CHECK (status IN ('IN_PROGRESS', 'COMPLETED'))` — `IN_PROGRESS` chỉ tồn tại trong TX chưa commit, sau commit luôn là `COMPLETED`)
  - `transaction_id BIGINT NULL` *(FK nội bộ cùng module `Transaction` tới `banking_transaction(id)`)*
  - `response_status INT NULL`
  - `response_body_json JSON NULL`
  - `created_at DATETIME(6) NOT NULL`
  - `completed_at DATETIME(6) NULL`
  - `expires_at DATETIME(6) NULL` *(`NULL` lúc claim `IN_PROGRESS`; khi chuyển sang `COMPLETED` bắt buộc bằng `completed_at + INTERVAL 24 HOUR`)*
  - Constraints & Indexes:
    - `UNIQUE KEY uk_idempotency_scope_key (principal_id, operation, idempotency_key)`
    - `CONSTRAINT fk_idempotency_tx FOREIGN KEY (transaction_id) REFERENCES banking_transaction(id)`
    - `CHECK ((status = 'IN_PROGRESS' AND completed_at IS NULL AND expires_at IS NULL) OR (status = 'COMPLETED' AND transaction_id IS NOT NULL AND response_status IS NOT NULL AND response_body_json IS NOT NULL AND completed_at IS NOT NULL AND expires_at IS NOT NULL))`
    - `INDEX idx_idempotency_expires_at (expires_at)` *(phục vụ dọn dẹp bản ghi quá hạn theo lô nhỏ)*

### Module 5: `ledger`
- **`ledger_account`**
  - `id BIGINT AUTO_INCREMENT PRIMARY KEY`
  - `code VARCHAR(64) NOT NULL UNIQUE` *(ví dụ `'SIMULATED_CASH'` hoặc `'CUST_ACC_<bank_account_id>'`)*
  - `account_type VARCHAR(32) NOT NULL` (`CHECK (account_type IN ('ASSET', 'LIABILITY'))`)
  - `normal_balance VARCHAR(16) NOT NULL` (`CHECK (normal_balance IN ('DEBIT', 'CREDIT'))`)
  - `owner_type VARCHAR(16) NOT NULL` (`CHECK (owner_type IN ('SYSTEM', 'CUSTOMER'))`)
  - `bank_account_id BIGINT NULL UNIQUE` *(NULL với `SIMULATED_CASH`; 1-1 với `bank_account.id` đối với tài khoản khách, không FK xuyên module)*
  - `currency VARCHAR(3) NOT NULL DEFAULT 'VND'` (`CHECK (currency = 'VND')`)
  - `created_at DATETIME(6) NOT NULL`

- **`journal`** *(bất biến – append-only)*
  - `id BIGINT AUTO_INCREMENT PRIMARY KEY`
  - `business_tx_id BIGINT NOT NULL UNIQUE` *(tham chiếu logic tới `banking_transaction.id`, không FK)*
  - `journal_type VARCHAR(32) NOT NULL` (`CHECK (journal_type IN ('DEPOSIT', 'TRANSFER', 'REVERSAL'))`)
  - `reversal_of_journal_id BIGINT NULL UNIQUE` *(FK nội bộ tự tham chiếu `journal(id)`, chặn hoàn tác lặp)*
  - `description VARCHAR(255) NULL`
  - `posted_at DATETIME(6) NOT NULL`
  - `CONSTRAINT fk_journal_reversal FOREIGN KEY (reversal_of_journal_id) REFERENCES journal(id)`

- **`posting`** *(bất biến – append-only)*
  - `id BIGINT AUTO_INCREMENT PRIMARY KEY`
  - `journal_id BIGINT NOT NULL`
  - `ledger_account_id BIGINT NOT NULL`
  - `line_no INT NOT NULL` (`CHECK (line_no >= 1)`)
  - `side VARCHAR(16) NOT NULL` (`CHECK (side IN ('DEBIT', 'CREDIT'))`)
  - `amount DECIMAL(19,0) NOT NULL` (`CHECK (amount > 0)`)
  - `created_at DATETIME(6) NOT NULL`
  - Constraints & Indexes:
    - `UNIQUE KEY uk_posting_journal_line (journal_id, line_no)`
    - `CONSTRAINT fk_posting_journal FOREIGN KEY (journal_id) REFERENCES journal(id)`
    - `CONSTRAINT fk_posting_ledger_account FOREIGN KEY (ledger_account_id) REFERENCES ledger_account(id)`
    - `INDEX idx_posting_account_created (ledger_account_id, created_at DESC)`

- **`balance_projection`** *(cập nhật đồng bộ bởi `Ledger`)*
  - `ledger_account_id BIGINT PRIMARY KEY`
  - `balance DECIMAL(19,0) NOT NULL DEFAULT 0` (`CHECK (balance >= 0)`)
  - `updated_at DATETIME(6) NOT NULL`
  - `CONSTRAINT fk_balance_ledger_account FOREIGN KEY (ledger_account_id) REFERENCES ledger_account(id)`
  - *(Chỉ lưu projection cho tài khoản `CUSTOMER`; tài khoản hệ thống `SIMULATED_CASH` không cập nhật bảng này để tránh contention khi nạp tiền đồng thời).*

### Module 6: `audit`
- **`audit_log`** *(bất biến – append-only)*
  - `id BIGINT AUTO_INCREMENT PRIMARY KEY`
  - `actor_user_id BIGINT NULL` *(NULL khi đăng nhập thất bại với email không tồn tại)*
  - `actor_role VARCHAR(32) NULL`
  - `action VARCHAR(64) NOT NULL` *(`DEPOSIT_COMPLETED`, `TRANSFER_COMPLETED`, `REVERSAL_COMPLETED`, `ACCOUNT_FROZEN`, `ACCOUNT_UNFROZEN`, `LOGIN_FAILED`, `ACCESS_DENIED_403`)*
  - `target_type VARCHAR(64) NULL` *(`ACCOUNT`, `TRANSACTION`, `AUTH`, `ENDPOINT`)*
  - `target_id VARCHAR(64) NULL`
  - `outcome VARCHAR(32) NOT NULL` (`CHECK (outcome IN ('SUCCESS', 'FAILURE', 'DENIED'))`)
  - `request_ip VARCHAR(45) NULL`
  - `metadata_json JSON NULL` *(không chứa password/token)*
  - `occurred_at DATETIME(6) NOT NULL`
  - Indexes: `idx_audit_occurred (occurred_at DESC)`, `idx_audit_actor (actor_user_id, occurred_at DESC)`, `idx_audit_action (action, occurred_at DESC)`.

---

## 4. Trigger & Phân quyền Bảo vệ Bất biến (MySQL 9.2)

### 4.1. Triggers chặn sửa/xóa (tạo trong Flyway migration)
Áp dụng cho `journal`, `posting` và `audit_log`:
- `trg_journal_no_update` (`BEFORE UPDATE`) & `trg_journal_no_delete` (`BEFORE DELETE`) → `SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'journal is immutable';`
- `trg_posting_no_update` (`BEFORE UPDATE`) & `trg_posting_no_delete` (`BEFORE DELETE`) → `SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'posting is immutable';`
- `trg_audit_log_no_update` (`BEFORE UPDATE`) & `trg_audit_log_no_delete` (`BEFORE DELETE`) → `SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'audit_log is immutable';`

### 4.2. Phân quyền tài khoản Runtime `bap_app` (Nguyên tắc Quyền Tối thiểu)
- Trên `journal`, `posting`, `audit_log`, `banking_transaction`, `ledger_account`: **chỉ `SELECT, INSERT`** *(không cấp `UPDATE`/`DELETE` vì R1 không có nghiệp vụ sửa đổi các bảng này)*.
- Trên `balance_projection`, `bank_account`, `customer_profile`, `user_account`: `SELECT, INSERT, UPDATE`.
- Trên `idempotency_record`: `SELECT, INSERT, UPDATE, DELETE` *(cần `DELETE` để dọn dẹp bản ghi quá 24 giờ)*.
- **Không cấp** quyền `DROP`, `ALTER`, `TRUNCATE`, `TRIGGER` hay global/schema-wide DML cho `bap_app`.
- **Kiểm chứng bắt buộc trên `bap_test`:**
  1. Kiểm tra `SHOW GRANTS FOR 'bap_app'@'...'` không chứa quyền thừa từ global/schema/role.
  2. Test riêng `bap_app` bị từ chối `UPDATE`/`DELETE` bởi MySQL grants, **và** test một user kiểm thử có quyền DML bị trigger chặn bằng `SQLSTATE '45000'`.
  3. Xác minh cấu hình trigger `DEFINER` và binary logging trên cả MySQL local lẫn CI container.
  4. Kiểm tra trực tiếp `CHECK` constraint, collation `utf8mb4_0900_bin` và triggers (vì Hibernate `ddl-auto: validate` không kiểm tra các invariant này).

---

## 5. Thứ tự Flyway Migration dự kiến (Release 1)
- `V1__init_identity_and_customer.sql` (`user_account`, `customer_profile`)
- `V2__init_account_and_ledger.sql` (`bank_account`, `ledger_account`, `journal`, `posting`, `balance_projection`, seed `SIMULATED_CASH`, triggers bất biến `journal`/`posting`)
- `V3__init_transaction_and_idempotency.sql` (`banking_transaction`, `idempotency_record`)
- `V4__init_audit_log.sql` (`audit_log`, triggers bất biến `audit_log`)
