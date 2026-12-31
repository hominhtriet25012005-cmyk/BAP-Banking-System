# ADR-003: Ranh giới Transaction đồng bộ, Khóa bi quan, Deadlock Retry & Idempotency

- **Trạng thái:** Approved (2026-12-31)
- **Ngày:** 2026-12-31
- **Phạm vi:** Release 1 – Core Banking MVP

---

## 1. Bối cảnh (Context)

Trong các hệ thống tài chính, 3 lỗi nghiêm trọng nhất thường xảy ra khi có nhiều request chạy song song hoặc mạng chập chờn là:
1. **Race condition / Double-spend:** Hai lệnh rút/chuyển chạy cùng tích tắc cùng đọc 1 số dư cũ dẫn đến âm tiền.
2. **Deadlock:** Giao dịch A chuyển `1 → 2` và Giao dịch B chuyển `2 → 1` khóa chéo nhau.
3. **Duplicate execution / Ambiguous commit:** Client gửi lại cùng lệnh chuyển tiền do timeout mạng hoặc mất kết nối ngay lúc DB đang `COMMIT`, gây trừ tiền 2 lần.

---

## 2. Quyết định Kiến trúc (Decision)

### 2.1. Ranh giới Local DB Transaction đồng bộ
- Toàn bộ giao dịch tiền (`DEPOSIT`, `TRANSFER`, `REVERSAL`) chạy đồng bộ trong **1 Local Database Transaction** trên cùng MySQL InnoDB datasource.
- `@Transactional` đặt tại **Application Service điều phối của module `Transaction`** (gọi qua Spring proxy, tuyệt đối không self-invocation).
- Các phương thức ghi dữ liệu của `AccountFacade`, `LedgerFacade`, và `AuditFacade` (cho giao dịch tài chính) sử dụng `Propagation.MANDATORY` để ép buộc phải tham gia transaction hiện hữu (fail fast nếu bị gọi sai ngoài transaction).
- **Trong 1 lần `COMMIT` nguyên tử phải có đủ:**
  1. Bản ghi `idempotency_record` (hoàn tất kèm snapshot phản hồi).
  2. Bản ghi `banking_transaction` (trạng thái `COMPLETED`).
  3. Các bản ghi `journal` + `posting` + cập nhật `balance_projection` (trong `Ledger`).
  4. Bản ghi `audit_log` bắt buộc (trong `Audit`).
- Nếu bất kỳ bước nào thất bại (bao gồm cả lỗi ghi `Audit` hoặc lỗi lúc `flush`/`commit`), toàn bộ transaction **rollback sạch**.

### 2.2. Giao thức Khóa bi quan (`Pessimistic Locking`)
Để ngăn race condition và triệt tiêu deadlock do khóa chéo, mọi luồng ghi tiền bắt buộc tuân thủ **thứ tự khóa toàn cục**:

1. **Bước 0 – Phân giải ID đích không khóa (chỉ với `TRANSFER`):** Vì API chuyển tiền nhận `targetAccountNumber`, `AccountFacade` thực hiện **scalar lookup không khóa** (`SELECT id FROM bank_account WHERE account_number = ?`) để lấy `targetAccountId` mà **không nạp JPA Entity vào Hibernate L1 Cache**.
2. **Bước 1 – Claim Idempotency:** `INSERT` bản ghi vào `idempotency_record` (trạng thái `IN_PROGRESS`, `completed_at = NULL`, `expires_at = NULL`) và **flush SQL ngay lập tức** trước khi khóa tài khoản (tránh JPA trì hoãn `INSERT` tới cuối TX).
3. **Bước 2 – Khóa `Account` theo `bank_account.id` tăng dần:**
   - Sắp xếp danh sách `bank_account.id` liên quan theo thứ tự **tăng dần** (`minId`, rồi `maxId`).
   - Thực hiện **từng truy vấn point lookup riêng rẽ** `SELECT ... FOR UPDATE WHERE id = ?` theo thứ tự đã sắp xếp (không dùng `WHERE id IN (...) ORDER BY id` vì SQL `ORDER BY` không đảm bảo thứ tự InnoDB đặt row lock).
   - **Kiểm tra lại trên dữ liệu vừa khóa:** khớp `account_number`, đúng chủ sở hữu, `sourceAccountId != targetAccountId`, và trạng thái `ACTIVE`.
   - Thao tác `ADMIN` khóa/mở khóa tài khoản (`FROZEN`/`ACTIVE`) cũng bắt buộc lấy **cùng row lock `FOR UPDATE`** trên `bank_account` trước khi đổi trạng thái và ghi audit trong cùng TX (nếu freeze commit trước thì transfer thấy `FROZEN`; nếu transfer đang giữ khóa thì freeze chờ tới khi transfer kết thúc).
4. **Bước 3 – Khóa `Ledger` (`balance_projection`) theo cùng thứ tự `bank_account.id` tăng dần:**
   - Dùng point lookup `SELECT ... FOR UPDATE WHERE ledger_account_id = ?` lần lượt tương ứng theo đúng thứ tự **`bank_account.id` tăng dần** (khớp 1-1 với `ledger_account.bank_account_id`).
   - **Quy tắc chống Hibernate L1 Cache cũ:** Tắt `spring.jpa.open-in-view: false`, dùng PersistenceContext mới cho mỗi attempt, không preload entity `Account`/`BalanceProjection` qua filter hay facade trước bước khóa.
- **Mức cô lập (Isolation Level):** Dùng mặc định `REPEATABLE READ` của MySQL InnoDB kết hợp khóa bằng PK/Unique point lookup trên bản ghi đã tồn tại (không phát sinh gap lock trên point lookup PK). Xác minh SQL do Hibernate sinh ra trong Integration Test.

### 2.3. Chiến lược Deadlock Retry & Xử lý Ambiguous Commit
- **Vị trí Retry:** Đặt ở **lớp ngoài `@Transactional`** (ví dụ `TransactionRetryExecutor` không có `@Transactional`, gọi sang bean `TransactionAttemptService` có `@Transactional` hoặc dùng `TransactionTemplate` độc lập) để đảm bảo **mỗi lần thử lại là một DB transaction mới hoàn toàn với PersistenceContext sạch**.
- **Danh sách lỗi được retry (Allowlist):**
  - MySQL Deadlock (`SQLState = 40001`, vendor error `1213` — InnoDB tự rollback toàn TX).
  - MySQL Lock Wait Timeout (vendor error `1205` — ứng dụng bắt buộc để toàn attempt fail và kết thúc rollback trước khi retry).
- **Ngân sách Retry & Timeout đồng bộ (Bounded Budget):** Tối đa **3 lần thử** (1 lần gốc + 2 lần retry), exponential backoff có jitter (`50ms`, `150ms` ± 30% random jitter), tổng deadline tối đa **2 giây**. Để deadline 2 giây có hiệu lực thực tế (vì mặc định `innodb_lock_wait_timeout` của MySQL là `50s`), cấu hình rõ timeout đồng bộ cho MySQL session (`innodb_lock_wait_timeout = 2`), Hikari connection timeout (`<= 1500ms`) và JDBC query timeout ở profile ứng dụng.
- **Xử lý Ambiguous Commit (mất kết nối/timeout ngay lúc `COMMIT`):**
  - Khi nhận lỗi transient/timeout ở pha commit và không chắc DB đã commit hay rollback:
    1. Mở 1 read-only transaction mới trên primary DB, tra cứu `idempotency_record` theo `(principal_id, operation, idempotency_key)`.
    2. Nếu đã có bản ghi `COMPLETED` → đối chiếu `request_hash` và trả lại response đã lưu (không bao giờ trừ tiền lần 2).
    3. Nếu chưa có bản ghi và còn ngân sách retry → thực hiện retry bằng **đúng `idempotency_key` ban đầu**.
    4. Nếu hết deadline vẫn chưa xác định được → trả **`503 Service Unavailable`** (Problem Details với `code = TRANSACTION_STATUS_UNKNOWN`, khuyến nghị client thử lại an toàn với **cùng `Idempotency-Key`**).

### 2.4. Thiết kế Idempotency đồng thời & Quy tắc Retention 24 giờ

- **Ràng buộc dữ liệu:** `UNIQUE KEY uk_idempotency_scope_key (principal_id, operation, idempotency_key)` trên các cột `NOT NULL`; `idempotency_key` là chuỗi ASCII opaque độ dài `1..128` ký tự (Frontend chuẩn hóa sinh UUIDv4), cột dùng collation `utf8mb4_0900_bin` (phân biệt hoa thường, `NO PAD`, nhất quán giữa HTTP và DB).
- **Request Fingerprint (`request_hash`):** Tính `SHA-256` trên **hợp đồng HTTP đã canonicalize** (ví dụ với `TRANSFER`: `sourceAccountId`, `targetAccountNumber` trim + uppercase, `amount` dạng chuỗi nguyên dương chuẩn, `description` trim và quy ước thống nhất `null`/rỗng). Bước kiểm tra replay chạy **sau khi xác thực & phân quyền**, và **trước khi** kiểm tra lại trạng thái/số dư tài khoản.
- **Luồng xử lý 1-Transaction (R1):**
  - *Request A:* `INSERT` claim (`status = 'IN_PROGRESS'`, `completed_at = NULL`, `expires_at = NULL`) → flush ngay → chạy nghiệp vụ → cập nhật chính dòng đó thành `status = 'COMPLETED'`, điền đủ `transaction_id`, `response_status`, `response_body_json`, `completed_at`, `expires_at = completed_at + 24 giờ` → `COMMIT`. *(Invariant: chỉ bản ghi `COMPLETED` mới từng được commit).*
  - *Request B trùng key đến song song:* Chờ MySQL phân xử tại `uk_idempotency_scope_key`:
    - Nếu A `COMMIT`: B bắt lỗi duplicate key của **đúng constraint `uk_idempotency_scope_key`** (kiểm tra SQLState `23000` / MySQL error `1062` + tên constraint, không phụ thuộc Hibernate luôn bọc thành `DuplicateKeyException`) → đảm bảo attempt lỗi đã rollback hoàn toàn → mở TX đọc mới → kiểm tra hạn sử dụng (`expires_at <= now_utc`) và so `request_hash`:
      - Khác `request_hash` → trả **`409 Conflict`** (`IDEMPOTENCY_KEY_CONFLICT`).
      - Quá hạn (`expires_at <= now_utc`) → trả **`409 Conflict`** (`IDEMPOTENCY_KEY_EXPIRED`).
      - Khớp `request_hash` và còn hạn → replay nguyên vẹn `response_status` (ví dụ `201`) và nội dung JSON snapshot đã lưu (bao gồm `balanceAfter` tại thời điểm giao dịch, không đọc lại số dư hiện tại).
    - Nếu A `ROLLBACK`: claim của A biến mất; B giành được khóa và thực thi bình thường (hoặc retry nếu dính lỗi cạnh tranh).
- **Lỗi nghiệp vụ (`INSUFFICIENT_FUNDS`, `ACCOUNT_FROZEN`, `LIMIT_EXCEEDED`):**
  - Rollback toàn bộ transaction và **giải phóng `idempotency_key`** (không commit trạng thái `FAILED` vĩnh viễn ở R1).
  - Quy ước bắt buộc cho Frontend: **sinh `Idempotency-Key` (UUIDv4) mới cho mỗi lần người dùng bấm nút Xác nhận giao dịch mới**; cấm tự phát lại một lệnh chưa rõ kết quả (`503 TRANSACTION_STATUS_UNKNOWN`) bằng key mới.
- **Quy tắc Retention 24 giờ & Giới hạn bảo đảm sau Cleanup:**
  - **Mốc tính 24 giờ:** Tính theo UTC từ `completed_at`: `expires_at = completed_at + INTERVAL 24 HOUR`. Dùng cùng điều kiện `expires_at <= now_utc` cho cả nhánh đọc lẫn cleanup.
  - **Dọn dẹp (Cleanup):** Xóa định kỳ theo lô nhỏ các bản ghi có `expires_at <= now_utc`.
  - **Giới hạn bảo đảm minh bạch:** Khi bản ghi quá hạn vẫn còn trong DB trước khi cleanup chạy, hệ thống trả `409 IDEMPOTENCY_KEY_EXPIRED`. **Sau khi bản ghi đã bị xóa khỏi DB**, cửa sổ bảo vệ chống trùng 24 giờ kết thúc (gửi lại cùng key sau khi đã bị xóa có thể tạo giao dịch mới nếu client không tự sinh key mới). Nếu về sau cần chặn vĩnh viễn sau 24 giờ sẽ giữ bảng tombstone lâu hơn ở R2/R3.

---

## 3. Lợi ích, Hạn chế & Đánh đổi

- **Lợi ích:** Mô hình 1-TX gọn, dễ kiểm chứng, không cần thiết kế lease/crash recovery phức tạp cho trạng thái `IN_PROGRESS` đã commit; triệt tiêu deadlock chéo tài khoản và bảo vệ an toàn trước ambiguous commit.
- **Hạn chế:**
  - Request trùng key đến song song phải chờ Request A commit/rollback xong (đánh đổi hợp lý vì TX chuyển tiền giữ rất ngắn, dưới vài chục mili-giây).
  - Không trả về trạng thái `202 Accepted / IN_PROGRESS` tức thời (để mở nâng cấp ở R3 nếu cần tải rất cao).

---

## 4. Cách Kiểm chứng (Verification)

Bộ Integration Test trên **MySQL Test DB** (không dùng `@Transactional` trên class test đa luồng; seed commit thật + cleanup theo thứ tự) phải chứng minh đủ các kịch bản:
1. 2 request trùng key + cùng payload bắn đồng thời → chỉ ghi sổ 1 lần, cả 2 nhận cùng kết quả snapshot.
2. 2 request trùng key + khác payload → request sau nhận `409 IDEMPOTENCY_KEY_CONFLICT`.
3. Request 1 lỗi nghiệp vụ (`INSUFFICIENT_FUNDS`) rollback → key được giải phóng, không có dòng sổ cái/audit giao dịch thành công.
4. 10 luồng chuyển tiền khác key cùng tranh chấp số dư của 1 tài khoản → không bao giờ âm số dư, đối soát khớp 100%.
5. Chuyển chéo đồng thời (`A → B` và `B → A`) → không deadlock (nhờ thứ tự khóa tăng dần) và số dư tổng bảo toàn.
6. Giả lập lỗi Deadlock / Lock wait timeout → chứng minh retry chạy trong TX mới và không trừ tiền 2 lần.
7. Giả lập lỗi ghi Audit → toàn bộ `banking_transaction`, `journal`, `posting`, `balance_projection` và `idempotency_record` đều rollback sạch.
8. Key đã quá `expires_at` (chưa bị dọn) → trả `409 IDEMPOTENCY_KEY_EXPIRED`.
