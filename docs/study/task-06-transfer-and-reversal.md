# Task 6 – Quy trình Chuyển tiền nội bộ VND & Hoàn tác (`Reversal`) (Slice 3)

> **Mục tiêu Task 6:** Hiểu trọn vẹn quy trình nghiệp vụ cốt lõi nhất của ngân hàng số — **Chuyển tiền nội bộ an toàn giữa 2 tài khoản dưới tải song song** (không Deadlock, không âm tiền, chống chuyển trộm IDOR, rollback khi lỗi Audit) và **Hoàn tác giao dịch (`Reversal`)** theo chuẩn kế toán sổ cái kép bất biến.

---

## 1. Quy trình 1: Chuyển tiền nội bộ VND (`POST /api/v1/transactions/transfers`)

Điểm khó nhất của chuyển tiền khác với nạp tiền là nó đụng tới **2 tài khoản khách hàng cùng lúc** (`source` và `target`) và người gửi chỉ nhập **số tài khoản đích (`BAP...`)** chứ không biết `targetAccountId`:

```mermaid
flowchart TD
    START["Khách A nhập TK nguồn, Số TK đích (BAP...), Số tiền, Nội dung -> Bấm Xác nhận (Frontend sinh UUIDv4 Idempotency-Key mới)"]
    VAL{"1. Validate đầu vào: amount chuỗi nguyên dương? Trong hạn mức 1k - 50tr? Key hợp lệ?"}
    ERR400["Trả 400 VALIDATION_ERROR hoặc 422 LIMIT_EXCEEDED"]
    SCALAR["2. Scalar Lookup KHÔNG khóa: AccountFacade tìm targetAccountId từ số tài khoản (KHÔNG nạp JPA Entity vào Hibernate Cache!)"]
    NOTFOUND{"Tìm thấy tài khoản đích & khác tài khoản nguồn?"}
    ERR404["Kiểm tra replay trước -> Nếu không có trả 404 hoặc 422 SAME_ACCOUNT_TRANSFER"]

    LOOP["3. TransferService (NGOÀI @Transactional): Vòng lặp tối đa 3 lần (deadline 2s) qua TransactionAttemptSupport"]
    CLAIM["4a. TransferAttemptService (Mở TX REQUIRES_NEW): INSERT + flush idempotency_record (IN_PROGRESS)"]
    LOCK_ACC["4b. Khóa CẢ 2 bank_account theo thứ tự ID TĂNG DẦN (minId trước, maxId sau) bằng 2 truy vấn FOR UPDATE riêng rẽ"]
    OWNER{"Tài khoản nguồn có thuộc về Khách A đang đăng nhập?"}
    ERR403["Rollback TX -> TransferService ghi Audit ACCESS_DENIED_403 độc lập -> Trả 403 ACCESS_DENIED"]
    ACTIVE{"Cả 2 tài khoản đều đang ACTIVE?"}
    ERR_FRZ["Rollback TX (giải phóng Idempotency-Key!) -> Trả 422 ACCOUNT_FROZEN"]

    SAVE_TX["4c. Lưu banking_transaction (TRANSFER) -> Gọi LedgerFacade.postTransfer()"]
    LEDGER["4d. Ledger khóa CẢ 2 balance_projection theo đúng thứ tự ID tăng dần -> Kiểm tra số dư nguồn >= amount"]
    FUNDS{"Đủ số dư?"}
    ERR_FUNDS["Rollback TX (giải phóng Idempotency-Key!) -> Trả 422 INSUFFICIENT_FUNDS"]
    POST["4e. Ghi Journal (TRANSFER) + 2 Posting cân bằng (DEBIT Nguồn / CREDIT Đích) -> Cập nhật cả 2 balance_projection"]
    AUD["4f. AuditFacade.recordInCurrentTransaction (TRANSFER_COMPLETED) -> Chốt idempotency_record = COMPLETED (hạn 24h)"]
    OK201["COMMIT nguyên tử -> Trả 201 Created + Biên lai + sourceBalanceAfter"]

    START --> VAL
    VAL -- "Sai" --> ERR400
    VAL -- "Đúng" --> SCALAR
    SCALAR --> NOTFOUND
    NOTFOUND -- "Không" --> ERR404
    NOTFOUND -- "Có" --> LOOP
    LOOP --> CLAIM
    CLAIM --> LOCK_ACC
    LOCK_ACC --> OWNER
    OWNER -- "Sai chủ (IDOR!)" --> ERR403
    OWNER -- "Đúng chủ" --> ACTIVE
    ACTIVE -- "Có bên FROZEN" --> ERR_FRZ
    ACTIVE -- "Cả 2 ACTIVE" --> SAVE_TX
    SAVE_TX --> LEDGER
    LEDGER --> FUNDS
    FUNDS -- "Thiếu tiền" --> ERR_FUNDS
    FUNDS -- "Đủ tiền" --> POST
    POST --> AUD
    AUD --> OK201
```

### 4 điểm kỹ thuật "ăn tiền" trong code Chuyển tiền bạn nên mở đọc:
1. **[TransferService.java](../../backend/src/main/java/com/bap/bank/transaction/internal/application/TransferService.java) (Scalar Lookup + Audit `403` ngoài TX):**
   - Trước khi mở transaction, ta gọi `accounts.findAccountIdByAccountNumberScalar(...)` chỉ lấy đúng **1 con số `Long`** (tránh làm bẩn Hibernate L1 Cache trước khi `SELECT ... FOR UPDATE`).
   - Nếu Khách B cố chuyển tiền từ tài khoản của Khách A, `TransferAttemptService` ném `403 ACCESS_DENIED` làm **rollback sạch giao dịch**, sau đó `TransferService` mới gọi `audit.recordSecurityEvent("ACCESS_DENIED_403")` ở ngoài TX để lưu vết kẻ gian mà không làm kẹt connection pool!
2. **[LedgerService.java](../../backend/src/main/java/com/bap/bank/ledger/internal/application/LedgerService.java) (`postTransfer`):**
   - Khóa 2 dòng `balance_projection` theo **đúng thứ tự `bankAccountId` tăng dần** giống hệt `AccountService.lockAccountsForUpdateInOrder(...)` → giữ trọn quy tắc khóa toàn cục **`Account → Ledger` tăng dần**, triệt tiêu Deadlock chéo `A → B` và `B → A`!
3. **[TransactionAttemptSupport.java](../../backend/src/main/java/com/bap/bank/transaction/internal/application/TransactionAttemptSupport.java):**
   - Tái sử dụng chung 1 bộ máy retry deadlock (`1213`/`1205`, tối đa 3 lần, jitter `±30%`, deadline 2 giây) và bắt lỗi trùng khóa `1062` (`uk_idempotency_scope_key`) cho cả 3 nghiệp vụ `DEPOSIT`, `TRANSFER` và `REVERSAL`.
4. **[Slice3AuditRollbackIT.java](../../backend/src/test/java/com/bap/bank/Slice3AuditRollbackIT.java):**
   - Dùng `@MockitoSpyBean` giả lập tình huống **ghi `audit_log` bị lỗi giữa chừng** → chứng minh toàn bộ tiền, sổ cái `journal`/`posting`, số dư `balance_projection` và `idempotency_record` đều **rollback sạch về 0 vết**, không bao giờ có tiền chuyển mà thiếu dấu vết kiểm toán!

---

## 2. Quy trình 2: Hoàn tác giao dịch (`REVERSAL` – Backend Service + IT ở Release 1)

Trong ngân hàng thật, **tuyệt đối cấm xóa (`DELETE`) hay sửa (`UPDATE`) giao dịch cũ**. Khi cần đảo một giao dịch, hệ thống tạo **1 giao dịch mới hoàn toàn ngược chiều** (UI Hoàn tác sẽ gắn với quy trình duyệt 2 bước Maker–Checker ở Release 2):

```mermaid
flowchart LR
    subgraph REV_TX["Hoàn tác Chuyển tiền (A -> B: 120.000đ)"]
        O1["Gốc (TRANSFER): DEBIT A / CREDIT B"] --> R1["Đảo (REVERSAL): DEBIT B 120k / CREDIT A 120k (Khóa A & B tăng dần, trả tiền từ B về A)"]
    end

    subgraph REV_DEP["Hoàn tác Nạp tiền (CASH -> C: 200.000đ)"]
        O2["Gốc (DEPOSIT): DEBIT SIMULATED_CASH / CREDIT C"] --> R2["Đảo (REVERSAL): DEBIT C 200k / CREDIT SIMULATED_CASH 200k (Chỉ khóa C, trừ số dư C về 0)"]
    end
```

### 4 Luật sắt của Hoàn tác (`Reversal`) trong Release 1 ([ReversalAttemptService.java](../../backend/src/main/java/com/bap/bank/transaction/internal/application/ReversalAttemptService.java) & [LedgerService.java](../../backend/src/main/java/com/bap/bank/ledger/internal/application/LedgerService.java)):
1. **Chỉ đảo giao dịch gốc (`DEPOSIT` hoặc `TRANSFER`):** Cấm đảo chồng lên một giao dịch `REVERSAL` (`422 REVERSAL_NOT_ALLOWED`).
2. **Mỗi giao dịch chỉ được hoàn tác toàn phần đúng 1 lần:** Bảo vệ kép bằng cả kiểm tra ứng dụng lẫn 2 ràng buộc `UNIQUE` trong MySQL (`banking_transaction.reversed_transaction_id` và `journal.reversal_of_journal_id`) → gọi lần 2 bị chặn **`409 ALREADY_REVERSED`**.
3. **Không làm âm tiền khách hàng:** Nếu người nhận (`B`) đã lỡ tiêu tiền không còn đủ số dư để trừ ngược → từ chối **`422 INSUFFICIENT_FUNDS`**.
4. **Tôn trọng trạng thái khóa:** Nếu bất kỳ tài khoản liên quan nào đang `FROZEN` → từ chối **`422 ACCOUNT_FROZEN`** (Admin phải mở khóa trước).

---

## 3. Thực hành Chuyển tiền thật trên Web & Soi MySQL Workbench

1. **Trong IntelliJ:** Bấm nút **Rerun (mũi tên xanh)** cho `BapBankingApplication` để nạp code Slice 3 lên cổng `8080`.
2. **Mở `http://localhost:5173`:**
   - Tạo 2 tài khoản khách hàng (ví dụ **An** và **Bình**), mỗi người bấm **"Mở tài khoản VND mới"** (ghi nhớ số tài khoản `BAP...` của Bình).
   - Đăng nhập Cổng Quản Trị (`admin@bapbank.local` / `Admin@Local2026`) nạp cho **An** `500000` VND.
   - Quay lại Cổng Khách Hàng của **An** → bấm tab **Chuyển tiền nội bộ** → nhập số tài khoản `BAP...` của Bình và chuyển `120000` VND!
3. **Mở MySQL Workbench chạy kiểm tra trên `bap_dev`:**
   ```sql
   USE bap_dev;
   -- Xem biên lai giao dịch DEPOSIT và TRANSFER
   SELECT id, tx_type, source_account_id, target_account_id, amount, status, created_at
   FROM banking_transaction ORDER BY id DESC;

   -- Xem sổ cái kép: thấy ngay 2 dòng DEBIT An 120000 / CREDIT Bình 120000!
   SELECT j.id AS journal_id, j.journal_type, p.line_no, la.code, p.side, p.amount
   FROM journal j
   JOIN posting p ON p.journal_id = j.id
   JOIN ledger_account la ON la.id = p.ledger_account_id
   ORDER BY j.id DESC, p.line_no ASC;
   ```

---

## 4. 3 Câu hỏi Phỏng vấn Đinh của Slice 3

1. **Nếu 10 luồng đồng thời cùng chuyển `100.000đ` từ 1 tài khoản chỉ có `500.000đ`, làm sao chắc chắn không bị trừ âm tiền?**
   → Nhờ `Pessimistic Locking` (`SELECT ... FOR UPDATE`) trên `bank_account` và `balance_projection`: 10 luồng buộc phải xếp hàng tuần tự tại dòng khóa của tài khoản nguồn. 5 luồng đầu đọc thấy đủ tiền và trừ dần về `0`; 5 luồng sau đọc thấy `0 < 100.000` và bị từ chối `422 INSUFFICIENT_FUNDS`. *(Đã chứng minh bằng bài test 10 thread thật trong [Slice3TransferAndReversalIT.java](../../backend/src/test/java/com/bap/bank/Slice3TransferAndReversalIT.java)!)*
2. **Tại sao chuyển tiền bằng `targetAccountNumber` phải dùng Scalar Lookup trước rồi mới khóa `FOR UPDATE` theo ID tăng dần?**
   → Vì để biết thứ tự `minId → maxId`, ta cần biết `targetAccountId` trước. Nếu dùng `findByAccountNumber` trả về JPA Entity thì Entity đó bị lưu vào **Hibernate First-Level Cache**, có thể khiến bước khóa sau đọc dữ liệu cũ; dùng Scalar Lookup chỉ trả `Long` giúp persistence context sạch hoàn toàn trước khi khóa!
3. **Nếu Khách hàng chuyển nhầm, tại sao ngân hàng không `DELETE` giao dịch cũ mà lại dùng `REVERSAL`?**
   → Sổ cái ngân hàng bắt buộc bất biến (*append-only*) để phục vụ kiểm toán và truy vết pháp lý. `REVERSAL` tạo một chứng từ mới đảo chiều `DEBIT ↔ CREDIT` trỏ về chứng từ gốc, giữ nguyên lịch sử gốc và dùng `UNIQUE(reversal_of_journal_id)` để không bao giờ hoàn tiền 2 lần!

---

👉 **Xong Task 6 rồi!** Tích `[x]` vào Task 6 trong [00-study-roadmap.md](./00-study-roadmap.md) nhé!
