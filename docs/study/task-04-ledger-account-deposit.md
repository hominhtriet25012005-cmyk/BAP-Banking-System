# Task 4 – Quy trình Tài khoản, Sổ cái kép (`Ledger`) & Nạp tiền Mô phỏng (Slice 2)

> **Mục tiêu Task 4:** Hiểu sâu cách một ngân hàng quản lý vòng đời tài khoản, mở sổ cái đi kèm, hạch toán Nợ/Có cho giao dịch nạp tiền, bảo vệ sổ cái 3 lớp và đối soát số dư khớp 100%.

---

## 1. Quy trình 1: Khách hàng Mở Tài khoản Thanh toán VND (`POST /api/v1/accounts`)

Trong ngân hàng thật, **một tài khoản giao dịch của khách hàng (`bank_account`) không bao giờ tồn tại trơ trọi một mình** — ngay giây phút mở tài khoản, Phòng Kế toán (`Ledger`) phải mở ngay một **tài khoản sổ cái (`ledger_account`)** tương ứng và đặt **số dư ban đầu (`balance_projection = 0`)**:

```mermaid
flowchart TD
    CLICK["Khách bấm 'Mở tài khoản VND mới' trên Customer Portal"]
    LOOP["AccountController: Vòng lặp tối đa 3 lần (phòng hiếm gặp trùng số TK ngẫu nhiên)"]
    TX["AccountService.openAccount() mở @Transactional"]
    CUS["1. Hỏi CustomerFacade: lấy customerId từ userId trong JWT"]
    GEN["2. Sinh số tài khoản mô phỏng 'BAP' + 10 chữ số & INSERT bank_account (ACTIVE)"]
    COLL{"Bị trùng account_number (lỗi 1062)?"}
    RETRY["Rollback TX hiện tại -> Quay lại vòng lặp sinh số mới"]
    LEDGER["3. Gọi LedgerFacade.provisionCustomerAccount(bankAccountId)"]
    LEDGER_DB["Ledger INSERT ledger_account (LIABILITY/CREDIT) + balance_projection (0 VND)"]
    DONE["4. COMMIT cùng lúc -> Trả 201 Created (Số dư: 0 VND)"]

    CLICK --> LOOP
    LOOP --> TX
    TX --> CUS
    CUS --> GEN
    GEN --> COLL
    COLL -- "Hiếm gặp: Trùng" --> RETRY
    RETRY --> LOOP
    COLL -- "Không trùng" --> LEDGER
    LEDGER --> LEDGER_DB
    LEDGER_DB --> DONE
```

- **File code thật:** [AccountController.java](../../backend/src/main/java/com/bap/bank/account/internal/web/AccountController.java), [AccountService.java](../../backend/src/main/java/com/bap/bank/account/internal/application/AccountService.java), [LedgerService.java](../../backend/src/main/java/com/bap/bank/ledger/internal/application/LedgerService.java).

---

## 2. Vòng đời Tài khoản & Quy trình Admin Khóa / Mở khóa (`stateDiagram-v2`)

```mermaid
stateDiagram-v2
    [*] --> ACTIVE : Khách mở tài khoản (POST /api/v1/accounts)
    ACTIVE --> FROZEN : Admin Khóa (PATCH /admin/accounts/id/status + lý do + Audit ACCOUNT_FROZEN)
    FROZEN --> ACTIVE : Admin Mở khóa (PATCH /admin/accounts/id/status + lý do + Audit ACCOUNT_UNFROZEN)

    note right of ACTIVE
        Được phép nhận Nạp tiền,
        Chuyển tiền và Hoàn tác.
    end note

    note right of FROZEN
        Mọi lệnh Nạp tiền, Chuyển tiền,
        Hoàn tác đều bị từ chối 422 ACCOUNT_FROZEN!
    end note
```

**Chi tiết kỹ thuật cực quan trọng ở [AccountService.java](../../backend/src/main/java/com/bap/bank/account/internal/application/AccountService.java) (`updateAccountStatus`):**
1. Trước khi đổi `ACTIVE ↔ FROZEN`, Admin phải lấy **khóa hàng `SELECT ... FOR UPDATE`** trên đúng dòng `bank_account` đó — **dùng chung ổ khóa với lệnh nạp/chuyển tiền** để 2 thao tác không bao giờ chạy chồng chéo lên nhau!
2. Nếu tài khoản đã `FROZEN` rồi mà Admin lại bấm khóa lần nữa → từ chối `422 INVALID_ACCOUNT_STATUS_TRANSITION` để không làm rác `audit_log`.
3. Ghi Audit `ACCOUNT_FROZEN` / `ACCOUNT_UNFROZEN` (kèm `reason` bắt buộc) **trong cùng transaction** → nếu ghi Audit lỗi thì trạng thái tài khoản cũng không đổi.

---

## 3. Quy trình 2: Hạch toán Nạp tiền Mô phỏng trong Phòng Kế toán (`Ledger`)

Khách hàng **không thể tự bấm nạp tiền**. Chỉ `ADMIN` vào Backoffice Portal thực hiện nạp tiền mô phỏng (hạn mức R1: **`1.000 – 50.000.000 VND`/lần**).

```mermaid
flowchart LR
    CASH["Quỹ tiền mô phỏng của Ngân hàng (SIMULATED_CASH - Loại: ASSET)"]
    CUST["Tài khoản Tiền gửi của An (CUST_ACC_1 - Loại: LIABILITY)"]

    CASH -- "Dòng 1: DEBIT +500.000 VND (Tài sản ngân hàng TĂNG)" --> J["Chứng từ Journal #1 (Loại: DEPOSIT, UTC)"]
    J -- "Dòng 2: CREDIT +500.000 VND (Tiền gửi của An TĂNG)" --> CUST
    CUST -- "Cập nhật đồng bộ trong cùng TX" --> BP["balance_projection: 0 -> 500.000 VND"]
```

### Đọc hiểu 3 tính chất quan trọng trong [LedgerService.java](../../backend/src/main/java/com/bap/bank/ledger/internal/application/LedgerService.java):
1. **Không khóa nóng `SIMULATED_CASH`:**
   - Trong `postDeposit(...)`, code chỉ gọi `balances.findByLedgerAccountIdForUpdate(target.getId())` (chỉ khóa dòng số dư của khách hàng nhận tiền).
   - *Vì sao?* Nếu 10 Admin nạp tiền cho 10 khách khác nhau cùng lúc, mọi lệnh chạy song song không bị tắc nghẽn tại `SIMULATED_CASH`!
2. **Bảo vệ tràn số (`Overflow Guard`):**
   - Trước khi cộng `balanceAfter = balance + amount`, code kiểm tra `balanceAfter <= 9,999,999,999,999,999,999` (`DECIMAL(19,0)`) và `amount` phải là số nguyên dương (không thập phân).
3. **Đối soát toàn hệ thống (`reconcileAllBalances()`):**
   - Chạy trong `@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ, propagation = Propagation.REQUIRES_NEW)` để chụp đúng **1 ảnh chụp nhất quán**.
   - Kiểm tra đủ 4 bất biến kế toán:
     1. Mọi `journal` đều có `>= 2` dòng và `SUM(DEBIT) == SUM(CREDIT)`.
     2. Mọi tài khoản khách đều có dòng `balance_projection`.
     3. Với từng khách: `balance_projection.balance == SUM(CREDIT) - SUM(DEBIT)`.
     4. Toàn hệ thống: `Số dư SIMULATED_CASH == Tổng balance_projection của toàn bộ khách hàng`!

---

## 4. Ba lớp áo giáp bảo vệ Sổ cái bất biến (`journal`, `posting`, `audit_log`)

```mermaid
flowchart TD
    L1["Lớp 1 - Code (Spring Modulith + ArchUnit): Chỉ duy nhất LedgerFacade được ghi sổ cái"]
    L2["Lớp 2 - Quyền MySQL (bap_app): Chỉ cấp SELECT, INSERT - Cấm UPDATE/DELETE (lỗi 1142)"]
    L3["Lớp 3 - DB Trigger (MySQL 9.2): BEFORE UPDATE / BEFORE DELETE phát lỗi SQLSTATE 45000"]

    L1 --> L2 --> L3
```

---

👉 **Xong Task 4 rồi!** Tích `[x]` vào Task 4 trong [00-study-roadmap.md](./00-study-roadmap.md) và chuyển sang **[Task 5 – Quy trình An toàn Giao dịch, Thực hành MySQL Workbench & 12 Câu Phỏng vấn](./task-05-concurrency-locking-idempotency.md)** nhé!
