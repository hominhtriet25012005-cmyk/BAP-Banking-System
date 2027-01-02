# Task 5 – Quy trình Giao dịch An toàn, Thực hành MySQL & Ôn Phỏng vấn

> **Mục tiêu Task 5:** Hiểu tận gốc cách ngân hàng xử lý tình huống **mạng lag bấm đúp (`Idempotency-Key`)**, **chống tranh chấp đồng thời (`Locking & Deadlock Retry`)**, tự tay **soi 10 bảng MySQL thật** trên Workbench và nắm chắc **12 câu hỏi phỏng vấn Java Backend**.

---

## 1. Sơ đồ Quy trình Đầy đủ 1 Lệnh Nạp Tiền An Toàn (kể cả khi Mạng Lag / Bấm Đúp / Deadlock)

Đây là bức tranh hoàn chỉnh nhất về cách [DepositService.java](../../backend/src/main/java/com/bap/bank/transaction/internal/application/DepositService.java) (ngoài TX) phối hợp với [DepositAttemptService.java](../../backend/src/main/java/com/bap/bank/transaction/internal/application/DepositAttemptService.java) (trong TX):

```mermaid
flowchart TD
    START["Admin bấm 'Xác nhận nạp tiền' (Frontend tự sinh UUIDv4 Idempotency-Key mới)"]
    VAL{"1. Kiểm tra đầu vào: amount là chuỗi nguyên dương? Trong hạn mức 1k - 50tr? Có Idempotency-Key?"}
    ERR400["Trả 400 VALIDATION_ERROR hoặc 422 LIMIT_EXCEEDED"]
    HASH["2. Tính Request Hash (SHA-256 của targetAccountId + amount + description)"]

    LOOP["3. DepositService (NGOÀI @Transactional): Bắt đầu vòng lặp tối đa 3 lần (deadline 2 giây)"]
    EXEC["4. Gọi DepositAttemptService.execute() (Mở TX mới REQUIRES_NEW)"]

    STEP1["4a. INSERT + flush idempotency_record (IN_PROGRESS)"]
    STEP2["4b. Khóa bank_account (FOR UPDATE) -> Kiểm tra status == ACTIVE"]
    FROZEN{"Tài khoản bị FROZEN?"}
    ERR422["Rollback TX (tự giải phóng Idempotency-Key!) -> Trả 422 ACCOUNT_FROZEN"]

    STEP3["4c. INSERT banking_transaction (DEPOSIT) -> Gọi Ledger ghi Sổ cái kép + Cộng số dư"]
    STEP4["4d. Gọi Audit ghi DEPOSIT_COMPLETED (cùng TX) -> Cập nhật idempotency_record = COMPLETED (hạn 24h)"]
    OK201["COMMIT thành công -> Trả 201 Created + Biên lai"]

    CATCH{"Có lỗi SQL xảy ra lúc chạy TX?"}
    DUP{"Lỗi 1062 của đúng uk_idempotency_scope_key (Bấm đúp trùng key)?"}
    REPLAY["Mở TX đọc mới: Đọc bản ghi COMPLETED đã lưu"]
    EXP{"Quá hạn 24 giờ?"}
    ERR_EXP["Trả 409 IDEMPOTENCY_KEY_EXPIRED"]
    MATCH{"request_hash có khớp payload cũ?"}
    ERR_CONF["Trả 409 IDEMPOTENCY_KEY_CONFLICT"]
    REPLAY_OK["Phát lại nguyên biên lai 201 cũ (KHÔNG cộng tiền lần 2!)"]

    LOCK{"Lỗi Deadlock (1213) hoặc Lock Timeout (1205)?"}
    WAIT["Nghỉ 50ms/150ms (+/- 30% jitter) nếu còn hạn 2 giây -> Thử lại vòng lặp"]
    ERR503["Hết 3 lần / Hết 2 giây -> Trả 503 TRANSACTION_STATUS_UNKNOWN"]

    START --> VAL
    VAL -- "Sai" --> ERR400
    VAL -- "Đúng" --> HASH
    HASH --> LOOP
    LOOP --> EXEC
    EXEC --> STEP1
    STEP1 --> STEP2
    STEP2 --> FROZEN
    FROZEN -- "Có" --> ERR422
    FROZEN -- "Không" --> STEP3
    STEP3 --> STEP4
    STEP4 --> OK201

    EXEC -- "Ném lỗi SQL" --> CATCH
    CATCH --> DUP
    DUP -- "Đúng" --> REPLAY
    REPLAY --> EXP
    EXP -- "Có" --> ERR_EXP
    EXP -- "Chưa" --> MATCH
    MATCH -- "Lệch" --> ERR_CONF
    MATCH -- "Khớp" --> REPLAY_OK
    DUP -- "Không" --> LOCK
    LOCK -- "Đúng" --> WAIT
    WAIT -- "Còn hạn" --> LOOP
    WAIT -- "Hết hạn" --> ERR503
```

---

## 2. Xem trước Quy trình Slice 3: Chống Deadlock khi Chuyển tiền chéo (`A → B` và `B → A`)

Tại sao ở **Slice 3** sắp tới, 2 người chuyển tiền qua lại cho nhau cùng một tích tắc vẫn **không bị Deadlock**?

```mermaid
flowchart LR
    subgraph BAD["Cách sai (Gây Deadlock!)"]
        T1B["Lệnh 1 (TK 5 -> TK 2): Khóa 5 trước, chờ 2"]
        T2B["Lệnh 2 (TK 2 -> TK 5): Khóa 2 trước, chờ 5"]
        T1B -. "Đứng chờ nhau mãi mãi!" .-> T2B
    end

    subgraph GOOD["Cách chuẩn BAP (Khóa theo ID tăng dần!)"]
        T1G["Lệnh 1 (TK 5 -> TK 2): Sắp xếp -> Khóa 2 trước, rồi khóa 5"]
        T2G["Lệnh 2 (TK 2 -> TK 5): Sắp xếp -> Cũng khóa 2 trước, rồi khóa 5"]
        T1G --> Q["Ai lấy được khóa 2 trước thì chạy xong trọn vẹn, người kia chạy ngay sau -> 0 Deadlock!"]
        T2G --> Q
    end
```

*(Hàm `AccountService.lockAccountsForUpdateInOrder` đã được viết sẵn ở Slice 2 để đón đúng quy trình này ở Slice 3!)*

---

## 3. Phòng Thực hành: 7 bài Soi dữ liệu thật trên MySQL Workbench

Bật **Backend (`8080` trong IntelliJ)** và **Frontend (`5173` trong VS Code)**, vào `http://localhost:5173`:
1. Đăng ký 1 Khách hàng mới → Đăng nhập Cổng Khách Hàng → bấm **"Mở tài khoản VND mới"**.
2. Thử nhập sai mật khẩu 1 lần lúc đăng nhập (để kích hoạt `LOGIN_FAILED`).
3. Đăng nhập Cổng Quản Trị (`admin@bapbank.local` / `Admin@Local2026`) → nạp thử `500000` VND → thử bấm **"Khóa"** rồi **"Mở khóa"** tài khoản đó.

Mở **MySQL Workbench** chạy từng câu SQL dưới đây trên `bap_dev` để nhìn tận mắt từng bảng hoạt động:

```sql
USE bap_dev;

-- Bài 1: Xem tài khoản đăng nhập (BCrypt) và hồ sơ khách hàng
SELECT id, email, role, status, created_at FROM user_account;
SELECT id, user_id, full_name, phone_number FROM customer_profile;

-- Bài 2: Xem cặp Tài khoản ngân hàng (Account) <-> Sổ cái & Số dư (Ledger)
SELECT ba.id AS bank_account_id, ba.account_number, ba.status,
       la.code AS ledger_code, la.account_type, bp.balance AS projected_balance_vnd
FROM bank_account ba
JOIN ledger_account la ON la.bank_account_id = ba.id
JOIN balance_projection bp ON bp.ledger_account_id = la.id;

-- Bài 3: Xem Sổ cái kép (Journal + Posting) - thấy rõ 2 dòng Nợ/Có cân bằng!
SELECT j.id AS journal_id, j.journal_type, j.business_tx_id, j.posted_at,
       p.line_no, la.code, la.account_type, p.side, p.amount
FROM journal j
JOIN posting p ON p.journal_id = j.id
JOIN ledger_account la ON la.id = p.ledger_account_id
ORDER BY j.id, p.line_no;

-- Bài 4: Tự chạy Đối soát số dư (Reconciliation) - drift_vnd phải luôn bằng 0!
SELECT la.code,
       bp.balance AS projection_vnd,
       COALESCE(SUM(CASE WHEN p.side = 'CREDIT' THEN p.amount ELSE -p.amount END), 0) AS ledger_sum_vnd,
       (bp.balance - COALESCE(SUM(CASE WHEN p.side = 'CREDIT' THEN p.amount ELSE -p.amount END), 0)) AS drift_vnd
FROM ledger_account la
JOIN balance_projection bp ON bp.ledger_account_id = la.id
LEFT JOIN posting p ON p.ledger_account_id = la.id
WHERE la.owner_type = 'CUSTOMER'
GROUP BY la.id, la.code, bp.balance;

-- Bài 5: Xem bảng chống bấm đúp (Idempotency-Key + SHA-256 hash + hạn 24h UTC)
SELECT id, principal_id, operation, idempotency_key, status,
       transaction_id, response_status, completed_at, expires_at
FROM idempotency_record
ORDER BY id DESC;

-- Bài 6: Xem Camera Kiểm toán (DEPOSIT_COMPLETED, LOGIN_FAILED, ACCOUNT_FROZEN...)
SELECT id, actor_user_id, actor_role, action, target_type, target_id,
       outcome, metadata_json, occurred_at
FROM audit_log
ORDER BY id DESC;

-- Bài 7: Thử "tấn công sửa lén sổ cái" (bỏ dấu -- đầu dòng để chạy thử -> Trigger sẽ chặn với lỗi 45000!):
-- UPDATE posting SET amount = 999999999 WHERE id = 1;
```

---

## 4. Ngân hàng 12 Câu hỏi Vấn đáp Đồ án & Phỏng vấn Fresher/Junior Java

1. **Tại sao chọn Modular Monolith (Spring Modulith) thay vì Microservices?**
   → Giữ được **1 Local DB Transaction chuẩn ACID** cho giao dịch tiền (tránh phức tạp Saga/mạng phân tán ở MVP), nhưng vẫn ép ranh giới module đóng, không vòng lặp và sở hữu dữ liệu độc lập bằng **Spring Modulith + ArchUnit**.
2. **Tại sao không tạo Foreign Key giữa `bank_account` và `customer_profile`?**
   → Vì thuộc 2 module khác nhau (`Account` vs `Customer`). Bỏ FK xuyên module để không khóa chặt schema/migration chéo nhau; thay vào đó dùng FK nội bộ trong cùng module và kiểm tra liên module qua **Public Facade** trong cùng transaction.
3. **Vì sao cấm `float`/`double` cho tiền tệ, và vì sao JSON API cũng truyền tiền bằng `String`?**
   → Tránh sai số dấu phẩy động IEEE-754 trong cả Java (`BigDecimal`), MySQL (`DECIMAL(19,0)`) và JavaScript (`Number` mất chính xác vượt $2^{53}-1$); còn dùng `AmountStringDeserializer` chặn cứng JSON number!
4. **Sổ cái kép là gì? Vì sao tiền gửi của khách hàng có loại `LIABILITY`?**
   → Mọi giao dịch có ít nhất 2 dòng Nợ/Có cân bằng và bất biến. Đứng ở góc nhìn kế toán ngân hàng, tiền khách gửi là khoản ngân hàng đang giữ hộ và **nợ khách** (`LIABILITY`) → tăng bên Có (`CREDIT`), giảm bên Nợ (`DEBIT`).
5. **Nếu `posting` là nguồn sự thật gốc, sao còn tạo thêm bảng `balance_projection`?**
   → Để đọc số dư trong 1ms mà không cần `SUM` hàng triệu dòng `posting`; `Ledger` cập nhật đồng bộ trong cùng TX và kiểm chứng độ chính xác bằng `reconcileAllBalances()` trong snapshot `REPEATABLE READ`.
6. **Làm sao bảo vệ sổ cái không bị sửa/xóa dữ liệu cũ?**
   → 3 lớp: (1) Application Single Writer (`LedgerFacade` + Modulith/ArchUnit), (2) MySQL grants chỉ `SELECT, INSERT` cho `bap_app` (lỗi `1142`), (3) DB Trigger `BEFORE UPDATE`/`BEFORE DELETE` báo `SQLSTATE 45000`.
7. **Mạng lag bấm đúp nút "Nạp tiền" 2 lần cùng tích tắc thì hệ thống xử lý thế nào?**
   → `UNIQUE(principal_id, operation, idempotency_key)` (collation `utf8mb4_0900_bin`). Request 1 `INSERT + flush` trước khi khóa tài khoản; Request 2 chờ ở unique index rồi nhận lỗi `1062`, mở TX đọc mới so `request_hash` và replay biên lai `201` cũ (hoặc trả `409` nếu khác payload/quá hạn 24h).
8. **Tại sao vòng lặp retry deadlock & bắt lỗi trùng key (`DepositService`) phải đặt NGOÀI `@Transactional`?**
   → Vì khi DB ném `1062`/`1213`/`1205`, transaction và Hibernate PersistenceContext đã hỏng (`rollback-only`). Tách ra ngoài để transaction lỗi rollback sạch trước khi mở `REQUIRES_NEW` mới để replay hoặc retry.
9. **Vì sao `AuditService` tách 2 hàm `MANDATORY` và `REQUIRES_NEW`?**
   → Audit giao dịch tiền & khóa tài khoản phải cùng sống/chết với nghiệp vụ (`MANDATORY`); còn Audit bảo mật (`LOGIN_FAILED`, `403`) phải chạy trên TX riêng (`REQUIRES_NEW`) để lưu được dấu vết ngay cả khi request bị từ chối.
10. **Vì sao lưu giờ UTC (`DATETIME(6)`) trong MySQL rồi mới đổi sang `Asia/Ho_Chi_Minh` ở Frontend?**
    → Chuẩn hóa 1 trục thời gian duy nhất giữa máy Windows Việt Nam và CI Linux UTC, tránh giới hạn năm 2038 của `TIMESTAMP`; đã kiểm chứng round-trip dưới cả 2 múi giờ JVM trong `MySqlTestDatabaseBaselineIT`.
11. **Chống IDOR như thế nào và vì sao trả `404` khi Khách A xem chi tiết tài khoản Khách B?**
    → Lấy `userId` từ JWT đã ký, suy ra `customerId`, lọc thẳng trong SQL (`findByIdAndCustomerId`). Trả `404` giúp chống dò ID tồn tại (*anti-enumeration*), còn sai Role vẫn trả `403` + ghi Audit `ACCESS_DENIED_403`.
12. **Vì sao dùng Flyway + `ddl-auto: validate` và tách 2 user `bap_migrator` / `bap_app`?**
    → Flyway quản lý lịch sử bảng, `CHECK`, `TRIGGER` chuẩn xác như Git; tách 2 user thực thi nguyên tắc quyền tối thiểu (*Least Privilege*), thu hẹp bán kính ảnh hưởng nếu ứng dụng có lỗ hổng.

---

👉 **Chúc mừng bạn đã hoàn thành trọn bộ 5 Task tự học nền tảng đến hết Slice 2!** Tích `[x]` vào Task 5 trong [00-study-roadmap.md](./00-study-roadmap.md) nhé!
