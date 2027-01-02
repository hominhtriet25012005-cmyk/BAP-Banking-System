# Task 1 – Từ điển Thuật ngữ Ngành Ngân hàng & Backend (Giải thích sâu)

> **Mục tiêu Task 1:** Hiểu tận gốc mọi thuật ngữ tiếng Anh chuyên ngành xuất hiện trong dự án BAP Bank theo đúng 4 câu hỏi: **(1) Là gì? → (2) Ví dụ đời thường → (3) Không có nó thì bị lỗi gì? → (4) Nằm ở file code nào?**

---

## Nhóm A: Nghiệp vụ Kế toán & Tiền tệ Ngân hàng

### 1. Double-entry Ledger (Sổ cái kép)
- **Là gì?** Phương pháp ghi sổ kế toán bắt buộc của mọi ngân hàng: mỗi lần tiền dịch chuyển đều phải ghi ít nhất **2 dòng đối ứng** sao cho **Tổng Nợ (`DEBIT`) = Tổng Có (`CREDIT`)**.
- **Ví dụ đời thường:** An đưa Bình 50.000đ. Không chỉ ghi *"Bình +50k"* mà phải ghi cả 2 vế: *"An mất 50k (Nợ An)"* và *"Bình nhận 50k (Có Bình)"*.
- **Nếu không có thì gặp lỗi gì?** Nếu chỉ `UPDATE accounts SET balance = balance + 50000`, khi hệ thống bị bug hoặc nhân viên sửa tay DB, không ai biết 50.000đ đó từ đâu sinh ra — tổng tiền toàn ngân hàng bị lệch mà không thể truy vết!
- **File code thật:** [LedgerService.java](../../backend/src/main/java/com/bap/bank/ledger/internal/application/LedgerService.java) và [JournalEntity.java](../../backend/src/main/java/com/bap/bank/ledger/internal/domain/JournalEntity.java).

### 2. Asset (Tài sản) vs Liability (Nợ phải trả) · Debit (Ghi Nợ) vs Credit (Ghi Có)
- **Là gì?** Cách ngân hàng phân loại bản chất của từng tài khoản kế toán:
  - **`ASSET` (Tài sản của ngân hàng):** Tiền mặt trong két hoặc quỹ mô phỏng `SIMULATED_CASH` ngân hàng đang cầm → **DEBIT = Tăng (+)**, **CREDIT = Giảm (-)**.
  - **`LIABILITY` (Nợ phải trả của ngân hàng):** Tiền gửi trong tài khoản thanh toán của khách hàng (An, Bình). Gọi là "Nợ" vì **đứng ở góc nhìn của ngân hàng**, ngân hàng đang giữ hộ tiền của khách và **nợ khách khoản đó** → **CREDIT = Tăng (+)**, **DEBIT = Giảm (-)**.
- **Ví dụ đời thường:** Khi nhận lương, tin nhắn Vietcombank ghi **"+10.000.000đ (Ghi Có / Credit)"** vì ngân hàng vừa nợ bạn thêm 10 triệu. Khi bạn quẹt thẻ mua đồ, tin nhắn ghi **"Ghi Nợ / Debit"** vì ngân hàng giảm khoản nợ với bạn!
- **Nếu hiểu sai thì gặp lỗi gì?** Cộng trừ ngược dấu số dư hoặc làm sai phương trình cân bằng kế toán (`Tổng Tài sản = Tổng Nợ phải trả`).
- **File code thật:** [LedgerAccountType.java](../../backend/src/main/java/com/bap/bank/ledger/internal/domain/LedgerAccountType.java), [PostingSide.java](../../backend/src/main/java/com/bap/bank/ledger/internal/domain/PostingSide.java).

### 3. Journal (Chứng từ) & Posting (Dòng định khoản)
- **Là gì?**
  - **`journal`:** Tờ phiếu hạch toán tổng của **1 giao dịch** (ví dụ: phiếu nạp tiền số #10, loại `DEPOSIT`, lúc 10:00 UTC).
  - **`posting`:** Các dòng chi tiết nằm trên tờ phiếu đó (Dòng 1: `DEBIT SIMULATED_CASH 100.000`, Dòng 2: `CREDIT An 100.000`).
- **Nếu không tách 2 bảng thì sao?** Không gom nhóm được các dòng thuộc cùng 1 giao dịch để kiểm tra điều kiện cân bằng `SUM(DEBIT) == SUM(CREDIT)` và không thể gắn tham chiếu hoàn tác `reversal_of_journal_id`.
- **File code thật:** [JournalEntity.java](../../backend/src/main/java/com/bap/bank/ledger/internal/domain/JournalEntity.java), [PostingEntity.java](../../backend/src/main/java/com/bap/bank/ledger/internal/domain/PostingEntity.java).

### 4. Immutability (Tính bất biến) & Reversal (Bút toán hoàn tác)
- **Là gì?** Sổ cái giống sổ viết bằng **bút bi không được tẩy xóa (`UPDATE`/`DELETE`)**. Nếu lỡ hạch toán nhầm, ta phải lập một phiếu mới ngược chiều (**`Reversal`**) trả lại tiền và ghi rõ `reversal_of_journal_id` trỏ về phiếu gốc.
- **Nếu cho phép `DELETE` hoặc `UPDATE` thì sao?** Kẻ gian có thể sửa số tiền trong quá khứ hoặc xóa dấu vết rút trộm tiền mà kiểm toán không phát hiện được.
- **File code thật:** [V2__init_account_and_ledger.sql](../../backend/src/main/resources/db/migration/V2__init_account_and_ledger.sql) (các Trigger `BEFORE UPDATE` / `BEFORE DELETE` báo lỗi `45000`).

### 5. Source of Truth (Nguồn sự thật gốc), Balance Projection (Số dư tổng hợp) & Reconciliation (Đối soát)
- **Là gì?**
  - **Source of Truth:** Bảng `posting` lưu từng biến động từ xưa tới nay là sự thật gốc đáng tin nhất.
  - **Balance Projection:** Bảng `balance_projection` lưu sẵn con số tổng cuối cùng (ví dụ `500.000`) để mở app lên thấy số dư ngay trong 1 mili-giây mà không cần cộng lại hàng triệu dòng `posting`.
  - **Reconciliation (Đối soát):** Cuối ngày (hoặc trong test), máy cộng lại toàn bộ `posting` và so sánh với `balance_projection` — nếu lệch dù chỉ **1 đồng** là báo động đỏ!
- **File code thật:** [BalanceProjectionEntity.java](../../backend/src/main/java/com/bap/bank/ledger/internal/domain/BalanceProjectionEntity.java) và hàm `reconcileAllBalances()` trong [LedgerService.java](../../backend/src/main/java/com/bap/bank/ledger/internal/application/LedgerService.java).

### 6. BigDecimal · DECIMAL(19,0) · Decimal String
- **Là gì?** Cách lưu và truyền tiền tệ chính xác 100% không sai số:
  - Java dùng **`BigDecimal`** (cấm `float`/`double` vì `0.1 + 0.2 = 0.30000000000000004` trong hệ nhị phân!).
  - MySQL dùng **`DECIMAL(19,0)`** (lưu số nguyên VND lên tới 19 chữ số).
  - JSON API truyền **`Decimal String`** (`"500000"` thay vì số `500000`) vì JavaScript ở Frontend chỉ có kiểu `Number` (dễ mất độ chính xác khi số tiền rất lớn).
- **File code thật:** [VndAmountParser.java](../../backend/src/main/java/com/bap/bank/transaction/internal/application/VndAmountParser.java), [AdminDepositController.java](../../backend/src/main/java/com/bap/bank/transaction/internal/web/AdminDepositController.java), [client.ts](../../frontend/src/api/client.ts) (`formatVnd`).

---

## Nhóm B: Giao dịch, Đồng thời & Chống lỗi Mạng

### 7. Local DB Transaction (ACID) & Rollback
- **Là gì?** Gom nhiều câu SQL (lưu giao dịch + ghi sổ cái + cập nhật số dư + ghi audit) vào 1 hộp nguyên tử (**Atomic**): thành công thì cùng lưu (`COMMIT`), lỗi dù chỉ 1 bước nhỏ thì hủy sạch mọi bước trước đó (**`ROLLBACK`**).
- **Ví dụ đời thường:** Mua hàng trả tiền mặt: tay trái nhận hàng, tay phải đưa tiền cùng lúc — không thể có chuyện mất tiền mà không có hàng!
- **File code thật:** [DepositAttemptService.java](../../backend/src/main/java/com/bap/bank/transaction/internal/application/DepositAttemptService.java).

### 8. Transaction Propagation (`MANDATORY` vs `REQUIRES_NEW`)
- **Là gì?** Luật quy định khi Service A gọi Service B thì transaction hoạt động ra sao:
  - **`MANDATORY`:** Bắt buộc phải nằm trong 1 transaction đang mở sẵn (nếu ai đó gọi lẻ bên ngoài sẽ báo lỗi ngay) → dùng cho `LedgerService.postDeposit` và `AuditService.recordInCurrentTransaction`.
  - **`REQUIRES_NEW`:** Bắt buộc mở 1 transaction mới độc lập hoàn toàn → dùng cho `AuditService.recordSecurityEvent` (lưu `LOGIN_FAILED`/`403` kể cả khi request thất bại) và `DepositAttemptService.execute` (để mỗi lần retry deadlock là 1 transaction sạch mới).
- **File code thật:** [AuditService.java](../../backend/src/main/java/com/bap/bank/audit/internal/application/AuditService.java), [DepositAttemptService.java](../../backend/src/main/java/com/bap/bank/transaction/internal/application/DepositAttemptService.java).

### 9. Pessimistic Locking (`SELECT ... FOR UPDATE`) & Deadlock
- **Là gì?**
  - **Pessimistic Locking (Khóa bi quan):** Khóa cứng dòng dữ liệu tài khoản trong MySQL suốt thời gian giao dịch chạy để 2 lệnh rút tiền bắn cùng 1 tích tắc phải xếp hàng lần lượt, không ai đọc nhầm số dư cũ dẫn đến âm tiền!
  - **Deadlock (Khóa chết):** Giao dịch 1 khóa Tài khoản A rồi chờ B; cùng lúc Giao dịch 2 khóa Tài khoản B rồi chờ A → đứng chờ nhau mãi mãi cho đến khi MySQL tự ngắt 1 bên (lỗi `1213`).
  - **Cách phòng chống:** Luôn khóa theo thứ tự **`account_id` tăng dần** (ID nhỏ trước, ID lớn sau) + đặt vòng lặp **Retry có jitter** ở bên ngoài `@Transactional`.
- **File code thật:** [AccountService.java](../../backend/src/main/java/com/bap/bank/account/internal/application/AccountService.java) (`lockAccountsForUpdateInOrder`) và [DepositService.java](../../backend/src/main/java/com/bap/bank/transaction/internal/application/DepositService.java).

### 10. Idempotency-Key · Request Hash (Fingerprint) · Replay
- **Là gì?** Cơ chế chống trừ tiền/nạp tiền 2 lần khi mạng lag hoặc người dùng bấm đúp nút xác nhận:
  - **`Idempotency-Key`:** Mã UUIDv4 duy nhất do Frontend tạo cho mỗi lần bấm nút xác nhận.
  - **`Request Hash`:** Mã băm SHA-256 của nội dung yêu cầu (tài khoản + số tiền + mô tả). Nếu gửi lại đúng key cũ nhưng đổi số tiền → báo lỗi `409 IDEMPOTENCY_KEY_CONFLICT`.
  - **`Replay`:** Nếu gửi lại đúng key cũ + đúng nội dung trong vòng 24 giờ → trả lại nguyên biên lai `201` đã lưu mà không ghi thêm tiền lần 2!
- **File code thật:** [IdempotencyKeyValidator.java](../../backend/src/main/java/com/bap/bank/transaction/internal/application/IdempotencyKeyValidator.java), [DepositService.java](../../backend/src/main/java/com/bap/bank/transaction/internal/application/DepositService.java).

---

## Nhóm C: Kiến trúc Phần mềm, Bảo mật & Database

### 11. Modular Monolith · Bounded Context · Public Facade · Data Ownership
- **Modular Monolith:** 1 ứng dụng duy nhất nhưng bên trong ngăn thành các module kín độc lập.
- **Bounded Context:** Ranh giới nghiệp vụ rõ ràng (ví dụ: `Account` chỉ lo trạng thái tài khoản, `Ledger` chỉ lo sổ cái & số dư).
- **Public Facade:** Cửa giao tiếp công khai của mỗi module (ví dụ `AccountFacade`, `LedgerFacade`); cấm module khác chọc vào gói `internal/` hay `Repository` bên trong.
- **Data Ownership:** Mỗi module sở hữu riêng các bảng MySQL của mình, không nối `FOREIGN KEY` xuyên module.
- **File code thật:** [BapArchitectureTest.java](../../backend/src/test/java/com/bap/bank/BapArchitectureTest.java) (tự động phạt lỗi đỏ nếu code vi phạm!).

### 12. JWT (Stateless Access Token) · BCrypt · RBAC · IDOR · Audit Log
- **`BCrypt`:** Thuật toán băm 1 chiều có muối (*salt*) để lưu mật khẩu an toàn (không thể dịch ngược ra mật khẩu gốc).
- **`JWT` (JSON Web Token):** Thẻ ra vào điện tử có chữ ký số (`HS256`), hết hạn sau 30 phút, chứa `userId`, `email`, `roles`. Server không cần lưu session trong RAM (*stateless*).
- **`RBAC` (Role-Based Access Control):** Phân quyền theo vai trò (`CUSTOMER` vs `ADMIN`).
- **`IDOR`:** Lỗ hổng khi người dùng sửa ID trên URL để xem trộm tài khoản người khác; BAP chống bằng cách lọc thẳng `customerId` từ JWT trong SQL và trả `404 Not Found` để không lộ ID tồn tại.
- **`Audit Log`:** Nhật ký bất biến ghi lại mọi hành động quan trọng (nạp tiền, khóa tài khoản, đăng nhập sai, truy cập trái phép `403`).
- **File code thật:** [JwtConfig.java](../../backend/src/main/java/com/bap/bank/identity/internal/infrastructure/JwtConfig.java), [SecurityConfig.java](../../backend/src/main/java/com/bap/bank/identity/internal/infrastructure/SecurityConfig.java).

### 13. Flyway Migration · Hibernate `validate` · Least Privilege · RFC 9457
- **`Flyway`:** Công cụ quản lý phiên bản cấu trúc bảng SQL (`V1`, `V2`, `V3`, `V4`) giống Git cho Database; tính mã băm checksum nên không được sửa file đã chạy.
- **`Hibernate ddl-auto: validate`:** Hibernate chỉ kiểm tra Entity Java có khớp 100% với bảng SQL do Flyway tạo hay không, không tự ý sửa bảng.
- **`Least Privilege`:** Tách tài khoản DB `bap_migrator` (tạo bảng) và `bap_app` (chạy app với quyền tối thiểu theo từng bảng).
- **`RFC 9457 Problem Details`:** Chuẩn JSON thống nhất cho mọi phản hồi lỗi REST API (`application/problem+json` kèm `errorCode` và `timestamp`).
- **File code thật:** [GlobalExceptionHandler.java](../../backend/src/main/java/com/bap/bank/shared/error/GlobalExceptionHandler.java), [mysql-init-local.sql](../../scripts/mysql-init-local.sql).

---

👉 **Xong Task 1 rồi!** Tích `[x]` vào Task 1 trong [00-study-roadmap.md](./00-study-roadmap.md) và chuyển sang **[Task 2 – Kiến trúc BAP & Tính chất tổ chức code](./task-02-architecture-and-modules.md)** nhé!
