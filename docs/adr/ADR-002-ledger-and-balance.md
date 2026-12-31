# ADR-002: Mô hình Sổ cái kép (Double-entry Ledger), Nạp tiền mô phỏng, Balance Projection & Reversal

- **Trạng thái:** Approved (2026-12-31)
- **Ngày:** 2026-12-31
- **Phạm vi:** Release 1 – Core Banking MVP

---

## 1. Bối cảnh (Context)

Hệ thống ngân hàng mô phỏng cần đảm bảo độ chính xác tuyệt đối cho các giao dịch VND: không mất tiền, không tạo tiền ngoài sổ cái, không sửa/xóa lịch sử kế toán, có khả năng hoàn tác có kiểm soát và đối soát được số dư bất kỳ thời điểm nào.

---

## 2. Quyết định Kiến trúc (Decision)

### 2.1. Đơn vị tiền tệ & Độ chính xác
- **Tiền tệ MVP:** Duy nhất `VND`.
- **Kiểu dữ liệu:** Java dùng `java.math.BigDecimal` (scale = `0` cho số tiền đã hạch toán; cấm `float`/`double`). MySQL lưu `DECIMAL(19,0)`. API truyền dạng **Decimal String** (ví dụ `"50000"`).
- **Quy tắc xác thực:** Từ chối ngay (`400 Bad Request`) các giá trị không phải số nguyên dương chuẩn (như `"100.50"`, `"-1000"`, `"00100"`), tuyệt đối không tự làm tròn ngầm.
- **Kiểm tra tràn số (Overflow Guard):** Kiểm tra ở Java trước khi cộng dồn để đảm bảo tổng `posting` và `balance_projection` không vượt giới hạn `DECIMAL(19,0)`.

### 2.2. Hệ thống tài khoản sổ cái (Chart of Accounts – R1)

| Mã / Loại | Account Type | Normal Balance | Chủ sở hữu | Vai trò trong R1 |
|---|---|---|---|---|
| `SIMULATED_CASH` | `ASSET` | `DEBIT` | `SYSTEM` | Tài khoản đối ứng hệ thống khi Admin thực hiện Nạp tiền mô phỏng. |
| `CUSTOMER_DEPOSIT_LIABILITY` | `LIABILITY` | `CREDIT` | `CUSTOMER` | Tài khoản tiền gửi của từng khách hàng (ánh xạ 1-1 với `bank_account_id` qua tham chiếu logic, không FK xuyên module). |

**Quy ước ảnh hưởng số dư theo Normal Balance:**
- Với `ASSET` (`SIMULATED_CASH`): `DEBIT` làm **tăng (+)**, `CREDIT` làm **giảm (-)**.
- Với `LIABILITY` (`CUSTOMER_DEPOSIT_LIABILITY`): `CREDIT` làm **tăng (+)**, `DEBIT` làm **giảm (-)**.

### 2.3. Mô hình Dữ liệu Sổ cái (`Ledger` Module)
Gồm 4 bảng nội bộ (FK nội bộ hoàn toàn trong module `Ledger`):
1. `ledger_account`: Khai báo từng tài khoản sổ cái (`SYSTEM` hoặc `CUSTOMER`).
2. `journal`: Đầu chứng từ hạch toán (`business_tx_id`, `journal_type` ∈ `{DEPOSIT, TRANSFER, REVERSAL}`, `posted_at` UTC, `reversal_of_journal_id` đặt `UNIQUE`).
3. `posting`: Các dòng định khoản thuộc `journal` (`journal_id`, `ledger_account_id`, `line_no`, `side` ∈ `{DEBIT, CREDIT}`, `amount DECIMAL(19,0) CHECK (amount > 0)`). Mọi `journal` bắt buộc có `>= 2` dòng và `SUM(DEBIT) == SUM(CREDIT)`.
4. `balance_projection`: Lưu số dư hiện hành của tài khoản khách (`ledger_account_id` PK/FK nội bộ, `balance DECIMAL(19,0) CHECK (balance >= 0)`, `updated_at` UTC).

### 2.4. Hạch toán 3 Nghiệp vụ lõi R1

1. **Nạp tiền mô phỏng (`DEPOSIT` – chỉ `ADMIN`):**
   - `DEBIT SIMULATED_CASH` (`amount`)
   - `CREDIT CUSTOMER_DEPOSIT_LIABILITY (target)` (`amount`)
   - Không áp dụng quỹ cấp vốn hữu hạn có cap trong R1; không khóa nóng dòng `balance_projection` cho `SIMULATED_CASH` để tránh tranh chấp khóa khi nhiều Admin nạp tiền đồng thời (số dư `SIMULATED_CASH` được tính trực tiếp từ `posting` khi đối soát).
2. **Chuyển tiền nội bộ (`TRANSFER` – `CUSTOMER`):**
   - `DEBIT CUSTOMER_DEPOSIT_LIABILITY (sender)` (`amount`)
   - `CREDIT CUSTOMER_DEPOSIT_LIABILITY (receiver)` (`amount`)
   - Yêu cầu `sender.balance >= amount`; cấm số dư âm.
3. **Hoàn tác giao dịch (`REVERSAL` – Backend Domain/Service + Integration Test ở R1, UI để sang R2):**
   - Chỉ chấp nhận hoàn tác giao dịch gốc có loại `DEPOSIT` hoặc `TRANSFER` (từ chối hoàn tác chồng lên một `REVERSAL`).
   - Ghi thêm 1 `journal` mới có `journal_type = REVERSAL`, `reversal_of_journal_id = original_journal_id`, sử dụng đúng toàn bộ số tiền giao dịch gốc và đảo chiều `DEBIT ↔ CREDIT` cho mọi dòng `posting` gốc:
     - *Hoàn tác `DEPOSIT` (nạp vào `B`):* `banking_transaction` lưu `source_account_id = B`, `target_account_id = NULL`; `Ledger` ghi `DEBIT CUSTOMER_DEPOSIT_LIABILITY (B)` / `CREDIT SIMULATED_CASH`; chỉ khóa và trừ `balance_projection` của `B`.
     - *Hoàn tác `TRANSFER` (`A → B`):* `banking_transaction` lưu `source_account_id = B`, `target_account_id = A`; `Ledger` ghi `DEBIT CUSTOMER_DEPOSIT_LIABILITY (B)` / `CREDIT CUSTOMER_DEPOSIT_LIABILITY (A)`; khóa và cập nhật `balance_projection` của cả `A` và `B` theo thứ tự `bank_account.id` tăng dần.
   - Ràng buộc `UNIQUE(reversal_of_journal_id)` (tại `journal`) và `UNIQUE(reversed_transaction_id)` (tại `banking_transaction`) đảm bảo mỗi giao dịch gốc chỉ được hoàn tác toàn phần **tối đa 1 lần**.
   - Sau khi khóa, nếu tài khoản nhận gốc (`B`) không đủ số dư để khấu trừ ngược (`balance < amount`) → **từ chối hoàn tác** (`INSUFFICIENT_FUNDS`), không cho số dư khách bị âm. Nếu tài khoản liên quan đang ở trạng thái `FROZEN` → **từ chối hoàn tác** (`ACCOUNT_FROZEN`, Admin cần mở khóa trước).

### 2.5. Quyền sở hữu Balance Projection & Đối soát (`Reconciliation`)
- **Source of Truth:** Bảng `posting` là nguồn sự thật cuối cùng.
- **Balance Projection:** Thuộc quyền sở hữu hoàn toàn của module **`Ledger`**, cập nhật đồng bộ trong cùng Local DB Transaction ngay sau khi append `journal`/`posting`.
- **Đối soát (`Reconciliation`):** Chạy truy vấn đối chiếu trong **cùng một consistent snapshot (`REPEATABLE READ`)** để:
  1. Kiểm tra mọi `journal` đều cân bằng (`SUM(DEBIT) == SUM(CREDIT)`).
  2. Phát hiện tài khoản khách bị thiếu dòng `balance_projection`.
  3. So sánh `balance_projection.balance` của từng tài khoản `LIABILITY` với:
     $$\text{ExpectedBalance} = \sum \text{amount}_{\text{CREDIT}} - \sum \text{amount}_{\text{DEBIT}}$$
  4. Tính số dư tổng của `SIMULATED_CASH` từ `posting` (`SUM(DEBIT) - SUM(CREDIT)`) và kiểm tra cân bằng tổng thể (`SIMULATED_CASH == Tổng số dư toàn bộ khách hàng`). Bất kỳ sai lệch nào đều phải báo lỗi ngay.

### 2.6. Cơ chế Bảo vệ Bất biến 3 Lớp ở Release 1
1. **Lớp 1 (Application Single Writer):** Chỉ `LedgerFacade` (bên trong module `Ledger`) được ghi `journal`/`posting` và kiểm tra `SUM(DEBIT) == SUM(CREDIT)` ở tầng Domain trước khi lưu.
2. **Lớp 2 (Database Privilege Separation):** Tách 2 tài khoản MySQL:
   - `bap_migrator`: Dùng cho Flyway migration & test setup (có quyền DDL).
   - `bap_app`: Tài khoản runtime của Spring Boot — **chỉ có quyền `SELECT, INSERT`** trên `journal` và `posting`, **không có `UPDATE`/`DELETE`**; riêng `balance_projection` có quyền `SELECT, INSERT, UPDATE`.
3. **Lớp 3 (Database Triggers):** Tạo `BEFORE UPDATE` và `BEFORE DELETE` triggers trên `journal` và `posting` phát lỗi `SQLSTATE '45000'` (`Ledger entries are immutable`).

---

## 3. Lợi ích, Hạn chế & Đánh đổi

- **Lợi ích:** Đảm bảo một đường ghi duy nhất cho cả bút toán và số dư (loại bỏ nguy cơ drift do gọi lệch); đọc số dư cực nhanh qua projection; tránh nghẽn khóa trên `SIMULATED_CASH`.
- **Đánh đổi có ý thức (không dùng Stored Procedure ở R1):**
  - MySQL `CHECK` constraint không kiểm tra được tổng nhiều dòng `posting`, và quyền `INSERT` đơn thuần về lý thuyết vẫn cho phép một câu SQL chạy tay bên ngoài chèn thêm dòng lẻ vào một `journal` cũ.
  - Ở R1, ta **không** dùng Stored Procedure làm đường ghi duy nhất để giữ trọn Domain logic trong Java (đúng tinh thần DDD/Clean Architecture của BAP) và giảm độ phức tạp bảo trì Flyway/JPA; rủi ro truy cập SQL ngoài ứng dụng được kiểm soát bằng tách tài khoản DB + đối soát định kỳ.

---

## 4. Cách Kiểm chứng (Verification)

1. **Unit Tests:** Kiểm tra từ chối journal lệch Nợ/Có, journal dưới 2 dòng, số tiền `<= 0`, số tiền tràn `DECIMAL(19,0)`.
2. **Integration Tests (MySQL Test DB):**
   - Kiểm tra nạp mô phỏng (`DEPOSIT`), chuyển tiền (`TRANSFER`) và hoàn tác (`REVERSAL`) ghi đủ `journal`, `posting`, `balance_projection`.
   - Kiểm tra thử `UPDATE`/`DELETE` trực tiếp lên `journal` và `posting` bị DB trigger & quyền `bap_app` chặn đứng.
   - Kiểm tra hoàn tác lần 2 trên cùng giao dịch bị chặn bởi `UNIQUE(reversal_of_journal_id)`.
   - Kiểm tra hoàn tác khi tài khoản nhận không đủ tiền bị từ chối và không làm âm số dư.
   - Kiểm tra đối soát (`Reconciliation`) khớp 100% sau chuỗi giao dịch đồng thời.
