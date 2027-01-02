# Sổ tay Học tập & Kiến trúc BAP Bank (Learning Notes)

> **Chủ sở hữu:** Hồ Minh Triết  
> **Mục đích:** Ghi chép toàn bộ kiến thức nghiệp vụ ngân hàng, thuật ngữ song ngữ Anh – Việt, kiến trúc phần mềm và giải thích code theo từng chặng học của dự án **BAP Digital Banking System (BAP Bank)**.  
> **Cập nhật lần cuối:** 2026-12-31 *(Đã có: Từ điển nền tảng, Bài 1/4, Bài 2/4, Bài 3/4 – gắn ADR-003, Bài 4/4 – gắn ADR-004 + ERD + API)*

---

## Mục lục
1. [Từ điển Song ngữ Anh – Việt (Core Glossary)](#1-từ-điển-song-ngữ-anh--việt-core-glossary)
2. [Bài 1/4 – Kiến trúc 6 Module Ngân hàng & Cách Giao tiếp](#2-bài-14--kiến-trúc-6-module-ngân-hàng--cách-giao-tiếp)
3. [Bài 2/4 – Sổ cái kép (Double-entry Ledger), Nạp tiền, Số dư & Hoàn tác](#3-bài-24--sổ-cái-kép-double-entry-ledger-nạp-tiền-số-dư--hoàn-tác)
4. [Bài 3/4 – Chuyển tiền an toàn (Transaction, Locking, Idempotency & Retry)](#4-bài-34--chuyển-tiền-an-toàn-gắn-adr-003)
5. [Bài 4/4 – Đăng nhập (JWT), Phân quyền (RBAC), Audit, ERD & API](#5-bài-44--đăng-nhập-phân-quyền-audit-erd--api-gắn-adr-004-erd--api)
6. [Nhật ký Code & Giải thích từng tính năng (Chặng 3)](#6-nhật-ký-code--giải-thích-từng-tính-năng-chặng-3) *(Sắp cập nhật khi bắt đầu code)*

---

## 1. Từ điển Song ngữ Anh – Việt (Core Glossary)

| Tiếng Anh | Tiếng Việt | Giải thích dễ nhớ |
|---|---|---|
| **Modular Monolith** | Khối đơn nhất theo module | Chạy **1 ứng dụng Spring Boot duy nhất** (dễ vận hành), nhưng bên trong chia thành các phòng/module kín độc lập. |
| **Package by Feature** | Chia gói theo tính năng | Chia thư mục theo nghiệp vụ (`account/`, `ledger/`, `transaction/`) thay vì dồn hết vào `controller/`, `service/`, `repository/`. |
| **Bounded Context** | Ranh giới miền nghiệp vụ | Phạm vi trách nhiệm rõ ràng của 1 module; không ánh xạ máy móc 1 phòng ban ngân hàng = 1 module code. |
| **Public Facade / API** | Cửa giao tiếp công khai | "Quầy lễ tân" của mỗi module; module khác chỉ được gọi qua đây, cấm chọc vào code `internal/` hay `Repository` bên trong. |
| **Data Ownership** | Quyền sở hữu dữ liệu | Mỗi module tự giữ bảng DB của mình; không tạo khóa ngoại (`Foreign Key`) xuyên module. |
| **Circular Dependency** | Phụ thuộc vòng tròn | Lỗi thiết kế khi Module A gọi B rồi B lại gọi ngược A — **tuyệt đối cấm**. |
| **Shared Kernel** | Lõi dùng chung tối giản | Thư mục chứa rất ít kiểu dữ liệu thật sự dùng chung; cấm biến thành "thùng rác" nhét mọi thứ vào. |
| **Double-entry Ledger** | Sổ cái kép | Mọi giao dịch tiền đều ghi ít nhất 2 dòng đối ứng sao cho **Tổng Nợ (`DEBIT`) = Tổng Có (`CREDIT`)**. |
| **Journal** | Chứng từ / Bút toán tổng | Đại diện cho 1 lần hạch toán (`DEPOSIT`, `TRANSFER`, `REVERSAL`), gom các dòng `posting` lại với nhau. |
| **Posting** | Dòng định khoản chi tiết | Từng dòng Nợ hoặc Có cụ thể gắn với 1 tài khoản sổ cái và 1 số tiền dương (`> 0`). |
| **Asset / Liability** | Tài sản / Nợ phải trả | Tiền quỹ ngân hàng cầm là **Asset**; tiền khách gửi vào ngân hàng là **Liability** (vì ngân hàng đang giữ hộ và phải trả khi khách rút). |
| **Debit / Credit** | Ghi Nợ / Ghi Có | **Mẹo nhớ cho tài khoản khách hàng (`LIABILITY`):** `CREDIT` = tiền VÀO (+), `DEBIT` = tiền RA (-). |
| **Immutability** | Tính bất biến | Dòng sổ cái đã ghi thì **cấm sửa (`UPDATE`) và cấm xóa (`DELETE`)** như viết bằng bút bi. |
| **Reversal** | Bút toán hoàn tác / đảo ngược | Cách sửa sai đúng chuẩn ngân hàng: ghi thêm 1 `journal` mới ngược chiều, tham chiếu về `journal` gốc. |
| **Source of Truth** | Nguồn dữ liệu chuẩn cuối cùng | Sổ cái (`posting`) là sự thật gốc đáng tin nhất để tính lại số dư. |
| **Balance Projection** | Bảng số dư tổng hợp | Bảng lưu sẵn số dư hiện tại để đọc nhanh (1ms), luôn cập nhật đồng bộ trong cùng giao dịch ghi sổ cái. |
| **Reconciliation** | Đối soát số dư | Kiểm tra chéo: cộng toàn bộ `posting` từ đầu xem có khớp 100% với `balance_projection` hay không. |
| **Pessimistic Locking** | Khóa bi quan | Khóa dòng dữ liệu trong MySQL (`SELECT ... FOR UPDATE`) để 2 giao dịch chạy cùng tích tắc không trừ lố tiền. |
| **Deadlock** | Khóa chết | Tình huống Giao dịch 1 chờ Giao dịch 2 mở khóa, còn Giao dịch 2 lại chờ Giao dịch 1 — tránh bằng cách luôn khóa theo `account_id` tăng dần. |
| **Idempotency** | Tính lũy đẳng (Chống trừ trùng) | Gửi cùng 1 yêu cầu nhiều lần (do lag mạng/bấm đúp) với cùng `Idempotency-Key` chỉ xử lý tiền đúng **1 lần**. |
| **Audit Log** | Nhật ký kiểm toán | "Camera an ninh" ghi lại ai làm gì, lúc nào, thành công hay thất bại. |
| **Approval Gate** | Cổng phê duyệt | Luật bắt buộc: AI chỉ được sửa code, đổi thiết kế, `commit` hoặc `push` sau khi Project Owner duyệt rõ ràng. |
| **ADR** *(Architecture Decision Record)* | Tài liệu ghi nhận quyết định kiến trúc | File ghi rõ: ta chọn cách làm nào, **vì sao chọn**, ưu/nhược điểm và cách kiểm chứng. |
| **IDOR** *(Insecure Direct Object Reference)* | Lỗ hổng truy cập tài nguyên người khác | Ví dụ An đổi URL `/accounts/1` thành `/accounts/2` để xem trộm tiền của Bình — Backend phải kiểm tra chủ sở hữu để chặn. |
| **RBAC** *(Role-Based Access Control)* | Phân quyền theo vai trò | Kiểm soát ai được gọi API nào dựa trên vai trò (`CUSTOMER` vs `ADMIN`). |
| **RFC 9457 Problem Details** | Chuẩn JSON báo lỗi REST API | Mọi lỗi từ Backend đều trả về chung 1 khuôn JSON (`status`, `title`, `detail`, `errorCode`, `timestamp`) để Frontend xử lý dễ dàng. |
| **Ambiguous Commit** | Trạng thái commit mơ hồ | Rớt mạng đúng tích tắc DB đang lưu tiền — app không biết DB đã lưu chưa nên phải kiểm tra lại theo `Idempotency-Key` trước khi thử lại. |
| **Scalar Lookup** | Truy vấn lấy giá trị đơn không nạp Entity | Chỉ lấy đúng 1 con số `id` từ MySQL (`SELECT id ...`) để Hibernate không lưu bản sao cũ vào bộ nhớ đệm (L1 Cache) trước khi khóa. |

---

## 2. Bài 1/4 – Kiến trúc 6 Module Ngân hàng & Cách Giao tiếp

### 2.1. Tại sao dùng Modular Monolith + Package by Feature?
- Thay vì chia theo tầng kỹ thuật toàn cục (`controller/`, `service/`, `repository/` dễ rối khi dự án lớn), BAP chia **1 ứng dụng Spring Boot duy nhất** thành **6 phòng kín theo tính năng**:
  ```text
  com.bap.bank
  ├── identity/      (Phòng 1: Identity & Access)
  ├── customer/      (Phòng 2: Customer)
  ├── account/       (Phòng 3: Account)
  ├── transaction/   (Phòng 4: Transaction)
  ├── ledger/        (Phòng 5: Ledger)
  └── audit/         (Phòng 6: Audit)
  ```

### 2.2. Trách nhiệm 6 Module trong Release 1
1. **`Identity & Access`:** Đăng ký, đăng nhập, phát hành & xác thực **JWT**, quản lý vai trò `CUSTOMER` / `ADMIN`.
2. **`Customer`:** Lưu hồ sơ khách hàng mô phỏng (họ tên, thông tin liên hệ mô phỏng).
3. **`Account`:** Mở tài khoản thanh toán, quản lý số tài khoản, trạng thái `ACTIVE` / `FROZEN`, xác định chủ sở hữu tài khoản *(không tự ý sửa số dư)*.
4. **`Transaction`:** Nhạc trưởng điều phối **Nạp tiền**, **Chuyển tiền**, **Hoàn tác**; kiểm tra hạn mức (`1.000đ – 50.000.000đ`), xử lý `Idempotency-Key` và thứ tự khóa.
5. **`Ledger`:** Nơi duy nhất được ghi sổ cái kép (`journal`, `posting`) và sở hữu bảng số dư (`balance_projection`).
6. **`Audit`:** Ghi nhật ký cho giao dịch tài chính thành công, đăng nhập sai, truy cập trái phép (`403`) và thao tác Admin (khóa/mở khóa tài khoản).

### 2.3. Sơ đồ phụ thuộc 1 chiều (Zero Circular Dependency)
```text
   [Transaction] ─────────────────────────┐
      │         │                         │
      ▼         ▼                         ▼
  [Account]  [Ledger]                  [Audit]
      │      (Độc lập, không            (Độc lập, không
      ▼       gọi ngược lên)             gọi ngược lên)
  [Customer]
      │
      ▼
[Identity & Access]
```

### 2.4. 3 Luật vàng được kiểm chứng tự động (Spring Modulith + ArchUnit)
1. **Closed Module & Public Facade:** Chỉ giao tiếp qua `Public Facade` + DTO, tuyệt đối cấm gọi trực tiếp `Repository` hay lớp `internal/` của module khác.
2. **No Cross-Module Foreign Keys:** Không nối khóa ngoại MySQL giữa 2 module khác nhau; kiểm tra tham chiếu hợp lệ qua Public Facade trong cùng DB transaction.
3. **Small Shared Kernel:** Không tạo thư mục dùng chung phình to, không mở khóa `OPEN` để lách lỗi test kiến trúc.

### 2.5. Ví dụ 5 bước: An chuyển 50.000đ cho Bình
1. `Identity & Access` xác thực JWT đúng là **An** (`CUSTOMER`).
2. `Transaction` nhận lệnh + `Idempotency-Key`, kiểm tra số tiền trong hạn mức `1.000 – 50.000.000 VND`.
3. `Account` (qua Facade) khóa tài khoản An & Bình theo `account_id` tăng dần, xác nhận đúng chủ tài khoản và cả 2 đang `ACTIVE`.
4. `Ledger` (qua Facade) kiểm tra An đủ tiền → ghi 2 dòng sổ cái (Nợ An 50k / Có Bình 50k) → cập nhật `balance_projection`.
5. `Audit` (qua Facade) ghi nhật ký thành công trong cùng DB transaction. Nếu bước 4 hoặc 5 lỗi → **Rollback toàn bộ**.

---

## 3. Bài 2/4 – Sổ cái kép (Double-entry Ledger), Nạp tiền, Số dư & Hoàn tác

### 3.1. Vì sao ngân hàng không chỉ dùng 1 cột `balance` rồi trừ thẳng?
- Nếu chỉ làm kiểu đơn giản `UPDATE accounts SET balance = balance - 40000`:
  - Không có dấu vết lịch sử gốc: tiền đi đâu, từ nguồn nào, tổng tiền toàn hệ thống có đang bị lệch hay không.
  - Nếu có lỗi bug hoặc ai đó sửa tay số dư trong DB, **không thể chứng minh hay đối soát lại được**.
- Với **Double-entry Ledger** (*Sổ cái kép*), mọi đồng tiền biến động đều phải có **chứng từ (`journal`)** gồm ít nhất **2 dòng (`posting`)** đối xứng sao cho **Tổng Nợ = Tổng Có**.

### 3.2. Bí kíp phân biệt `DEBIT` (Nợ) và `CREDIT` (Có) không bao giờ nhầm
Trong kế toán ngân hàng, mọi tài khoản sổ cái (`ledger_account`) thuộc một loại kế toán chuẩn (**Account Type**):

| Loại tài khoản sổ cái | Ví dụ trong BAP Bank | Bản chất kinh tế | Khi **DEBIT (Nợ)** | Khi **CREDIT (Có)** |
|---|---|---|---|---|
| **`ASSET`** *(Tài sản của ngân hàng)* | `SIMULATED_CASH` *(Quỹ tiền mô phỏng)* | Tiền mặt/nguồn quỹ mô phỏng ngân hàng nắm giữ | **Tăng (+)** | **Giảm (-)** |
| **`LIABILITY`** *(Nợ phải trả của ngân hàng)* | `CUSTOMER_DEPOSIT_LIABILITY` *(Tài khoản tiền gửi của An, Bình)* | Tiền khách gửi vào — ngân hàng đang giữ hộ và có nghĩa vụ trả lại | **Giảm (-)** | **Tăng (+)** |

> **Mẹo nhớ 1 câu:** Đứng ở góc nhìn khách hàng gửi tiền (`LIABILITY`), **Ghi Có (`CREDIT`) = Tiền cộng vào (+)**, **Ghi Nợ (`DEBIT`) = Tiền trừ ra (-)**! *(Đúng hệt tin nhắn biến động số dư của Vietcombank/MB/Techcombank ngoài đời).*

### 3.3. Cấu trúc 4 bảng cốt lõi của module `Ledger`
1. **`ledger_account`:** Danh sách các tài khoản kế toán (1 tài khoản hệ thống `SIMULATED_CASH`, và mỗi tài khoản ngân hàng của khách gắn với 1 `ledger_account` loại `LIABILITY`).
2. **`journal`:** Đầu phiếu hạch toán — chứa `business_transaction_id`, `journal_type` (`DEPOSIT` / `TRANSFER` / `REVERSAL`), `posted_at` (UTC), `reversal_of_journal_id` (chỉ có khi là hoàn tác, đặt `UNIQUE` để 1 giao dịch chỉ được hoàn tác tối đa 1 lần).
3. **`posting`:** Từng dòng Nợ/Có của 1 `journal` — chứa `journal_id` (FK nội bộ tới `journal`), `ledger_account_id` (FK nội bộ tới `ledger_account`), `side` (`DEBIT` hoặc `CREDIT`), `amount` (`DECIMAL(19,0)`, luôn `> 0`, Java dùng `BigDecimal`).
4. **`balance_projection`:** Lưu sẵn số dư hiện tại (`balance DECIMAL(19,0)`) của từng tài khoản khách để đọc tức thì, được **module `Ledger` tự cập nhật trong cùng transaction** khi ghi `posting`.

### 3.4. Ví dụ thực tế xuyên suốt 3 giao dịch (số liệu thật)

#### Giao dịch 1: Admin nạp mô phỏng 100.000 VND cho An (`DEPOSIT`)
- **Bảng `journal`:** `J1` | `type = DEPOSIT` | `reversal_of = NULL`
- **Bảng `posting`:**

| Journal | Tài khoản sổ cái | Loại | `side` | `amount` (VND) | Ảnh hưởng số dư |
|---|---|---|---|---:|---|
| `J1` | `SIMULATED_CASH` | `ASSET` | `DEBIT` | `100,000` | Quỹ mô phỏng `+100,000` |
| `J1` | `ACC_AN` | `LIABILITY` | `CREDIT` | `100,000` | Số dư An `+100,000` → **`100,000`** |

- *Kiểm tra cân bằng:* `Tổng DEBIT (100,000) == Tổng CREDIT (100,000)` ✅
- *Tại sao đẹp?* Không cần tạo tài khoản hệ thống bị âm tiền, và khách không thể tự bơm tiền — chỉ `ADMIN` gọi qua Backoffice Portal.

#### Giao dịch 2: An chuyển 40.000 VND cho Bình (`TRANSFER`)
- **Bảng `journal`:** `J2` | `type = TRANSFER` | `reversal_of = NULL`
- **Bảng `posting`:**

| Journal | Tài khoản sổ cái | Loại | `side` | `amount` (VND) | Ảnh hưởng số dư |
|---|---|---|---|---:|---|
| `J2` | `ACC_AN` | `LIABILITY` | `DEBIT` | `40,000` | Số dư An `-40,000` → **`60,000`** |
| `J2` | `ACC_BINH` | `LIABILITY` | `CREDIT` | `40,000` | Số dư Bình `+40,000` → **`40,000`** |

- *Kiểm tra cân bằng:* `Tổng DEBIT (40,000) == Tổng CREDIT (40,000)` ✅

#### Giao dịch 3: Hoàn tác giao dịch `J2` (`REVERSAL` – R1 làm ở Backend + Integration Test)
- **Tuyệt đối KHÔNG `DELETE` hay `UPDATE` `J2`!** Ta ghi thêm `J3` đảo ngược `DEBIT ↔ CREDIT`:
- **Bảng `journal`:** `J3` | `type = REVERSAL` | `reversal_of = J2`
- **Bảng `posting`:**

| Journal | Tài khoản sổ cái | Loại | `side` | `amount` (VND) | Ảnh hưởng số dư |
|---|---|---|---|---:|---|
| `J3` | `ACC_BINH` | `LIABILITY` | `DEBIT` | `40,000` | Số dư Bình `-40,000` → **`0`** |
| `J3` | `ACC_AN` | `LIABILITY` | `CREDIT` | `40,000` | Số dư An `+40,000` → **`100,000`** |

- **Luật R1 cho Reversal:**
  - Mỗi giao dịch gốc chỉ được hoàn tác toàn phần **1 lần duy nhất** (ép bằng ràng buộc `UNIQUE` trên `reversal_of_journal_id`).
  - Nếu Bình đã lỡ tiêu mất 40.000đ (không đủ số dư để trừ lại) → **từ chối hoàn tác** (không cho số dư khách bị âm trong MVP).

### 3.5. Chi tiết kỹ thuật quan trọng cần nhớ
1. **Bảo vệ tính bất biến (Immutability) bằng 3 lớp ở Release 1:**
   - *Lớp 1 (Ứng dụng):* Chỉ duy nhất `Ledger` (Application Single Writer) được ghi sổ, bảo vệ bằng Spring Modulith & ArchUnit.
   - *Lớp 2 (Phân quyền MySQL):* Tài khoản DB mà ứng dụng sử dụng lúc chạy chỉ có quyền **`SELECT`/`INSERT`** trên `journal` và `posting` *(còn bảng `balance_projection` vẫn được `UPDATE`)*.
   - *Lớp 3 (DB Trigger):* Gắn `BEFORE UPDATE` và `BEFORE DELETE` trigger trên `journal` và `posting` để MySQL báo lỗi ngay nếu bất kỳ ai cố sửa hoặc xóa bút toán cũ. *(Không dùng Stored Procedure ở R1 để giữ sạch Clean Architecture/DDD).*
2. **Tránh "nghẽn cổ chai" trên `SIMULATED_CASH`:**
   - Vì nhiều Admin có thể nạp tiền đồng thời, ở R1 ta **không khóa nóng dòng `balance_projection` của `SIMULATED_CASH`**; chỉ cần tính tổng `SIMULATED_CASH` từ bảng `posting` khi đối soát.
3. **Đối soát (`Reconciliation`):**
   - Trong cùng 1 snapshot nhất quán của MySQL, tính lại số dư từng tài khoản khách từ toàn bộ `posting` (`SUM(CREDIT) - SUM(DEBIT)` đối với `LIABILITY`) rồi so sánh với `balance_projection`. Nếu khác dù chỉ **1 VND** → phát hiện lỗi ngay!

---

## 4. Bài 3/4 – Chuyển tiền an toàn *(Gắn ADR-003)*

> **Tài liệu thiết kế chính thức:** [ADR-003-transaction-locking-idempotency.md](./adr/ADR-003-transaction-locking-idempotency.md)

### 4.1. Luồng chạy 1 giao dịch Chuyển tiền an toàn (`TRANSFER`)
Khi An bấm **"Chuyển 50.000đ cho Bình"** (app React tự sinh 1 `Idempotency-Key` dạng UUIDv4 mới tinh):
1. **Bước 0 – Tìm ID tài khoản nhận không khóa (*Scalar Lookup*):** Hỏi `AccountFacade` xem số tài khoản của Bình (`BAP1000000002`) ứng với `id` nào — chỉ lấy đúng con số `id`, **không nạp JPA Entity** để tránh dữ liệu cũ nằm trong Hibernate Cache.
2. **Bước 1 – Đặt chỗ chống bấm đúp (`Idempotency Claim`):** Ghi trước 1 dòng `IN_PROGRESS` vào `idempotency_record` và **flush SQL ngay lập tức**. Nếu An bấm đúp 2 lần cùng tích tắc, request thứ 2 sẽ bị MySQL chặn lại ngay tại cột `UNIQUE(principal_id, operation, idempotency_key)` để chờ request 1 xong!
3. **Bước 2 – Khóa `Account` theo thứ tự ID nhỏ → lớn:** Nếu An có `id = 5` và Bình có `id = 2`, ta luôn khóa `id = 2` trước rồi mới khóa `id = 5` bằng 2 câu `SELECT ... FOR UPDATE` riêng rẽ. Sau khi khóa xong mới kiểm tra lại: đúng chủ tài khoản, không tự chuyển cho mình, cả 2 đều `ACTIVE`. *(Admin khóa/mở khóa tài khoản cũng phải lấy đúng khóa này để không chạy đè vào giao dịch đang chuyển tiền!)*
4. **Bước 3 – Khóa `Ledger` (`balance_projection`) theo đúng thứ tự ID đó:** Kiểm tra An đủ tiền → ghi `journal` + 2 dòng `posting` → cập nhật `balance_projection` cho An và Bình.
5. **Bước 4 – Ghi `Audit Log` & Hoàn tất `Idempotency` → `COMMIT` một phát ăn ngay:** Cập nhật `idempotency_record` sang `COMPLETED` (lưu nguyên kết quả trả về + `expires_at = completed_at + 24 giờ`), ghi `audit_log` thành công rồi `COMMIT` toàn bộ cùng lúc!

### 4.2. Xử lý 3 tình huống sự cố ngoài đời thực
- **Tình huống 1 – Lỗi nghiệp vụ (An thiếu tiền `INSUFFICIENT_FUNDS` hoặc bị khóa `ACCOUNT_FROZEN`):** Toàn bộ DB Transaction **Rollback** → dòng `idempotency_record` biến mất (mở lại key). Frontend khi An bấm nút mới sẽ sinh key mới.
- **Tình huống 2 – Deadlock / Lock timeout:** Lớp **Retry nằm bên ngoài `@Transactional`** sẽ thử lại tối đa **3 lần** (nghỉ 50ms, 150ms có độ trễ ngẫu nhiên *jitter*, tổng deadline `<= 2 giây`), mỗi lần chạy trên một transaction và bộ nhớ Hibernate mới hoàn toàn.
- **Tình huống 3 – Mất mạng đúng lúc `COMMIT` (*Ambiguous Commit*):** App mở 1 truy vấn đọc kiểm tra xem `Idempotency-Key` đó đã `COMPLETED` chưa. Nếu có rồi → trả kết quả cũ (không bao giờ trừ lần 2). Nếu hết 2 giây vẫn chưa biết → trả lỗi **`503 TRANSACTION_STATUS_UNKNOWN`** để Frontend thử lại an toàn bằng **chính `Idempotency-Key` cũ**.

---

## 5. Bài 4/4 – Đăng nhập, Phân quyền, Audit, ERD & API *(Gắn ADR-004, ERD & API)*

> **Tài liệu thiết kế chính thức:** [ADR-004](./adr/ADR-004-security-rbac-audit.md) · [03-database-erd.md](./03-database-erd.md) · [04-api-contract.md](./04-api-contract.md)

### 5.1. Đăng nhập (`JWT`) & Phân quyền (`RBAC` + Chống `IDOR`)
- **Mật khẩu:** Không bao giờ lưu chữ thường; băm bằng **BCrypt** trước khi lưu vào `user_account`.
- **JWT Access Token (30 phút):** Sau khi đăng nhập đúng (`POST /api/v1/auth/login`), Backend dùng **Spring Security OAuth2 Resource Server (Nimbus)** ký 1 thẻ JWT chứa `userId`, `email`, `roles` (`ROLE_CUSTOMER` hoặc `ROLE_ADMIN`), `iss`, `aud`, `exp`. Mỗi lần gọi API sau đó, React gửi kèm header `Authorization: Bearer <token>`.
- **2 lớp bảo vệ quyền ở Backend:**
  1. **Lớp Role (`RBAC`):** Khách hàng (`CUSTOMER`) gọi vào `/api/v1/admin/**` (như nạp tiền hay xem sổ cái) sẽ bị chặn cứng `403 Forbidden`.
  2. **Lớp Chủ sở hữu (Chống `IDOR`):** Khách hàng A chỉ được xem/chuyển tiền từ tài khoản thuộc `customerId` của chính mình; mọi câu query danh sách giao dịch đều tự động gắn điều kiện lọc theo danh sách tài khoản của chính người gọi.

### 5.2. Hai chế độ ghi `Audit Log`
- **Giao dịch tiền & Admin khóa/mở khóa tài khoản:** Ghi **đồng bộ trong cùng Transaction** — nếu ghi `audit_log` lỗi thì giao dịch cũng rollback theo.
- **Đăng nhập sai (`401`) & Truy cập trái phép (`403`):** Ghi ở **1 Transaction ngắn riêng sau khi bị chặn** — để dù request thất bại thì dấu vết an ninh vẫn được lưu lại (và nếu DB audit lỗi tạm thời cũng không làm mất mã lỗi `401`/`403` trả về cho người dùng).

### 5.3. Tổng quan 10 bảng MySQL (ERD) & Bộ API v1
- **10 bảng chia đều 6 module:**
  - `identity`: `user_account`
  - `customer`: `customer_profile`
  - `account`: `bank_account`
  - `transaction`: `banking_transaction`, `idempotency_record` *(có FK nội bộ nối nhau)*
  - `ledger`: `ledger_account`, `journal`, `posting`, `balance_projection` *(có FK nội bộ nối nhau)*
  - `audit`: `audit_log`
- **Lưu ý thực chiến với MySQL & Hibernate:**
  - Dùng `VARCHAR` (thay vì `CHAR`) và `DATETIME(6)` lưu **UTC** để Hibernate `validate` chạy mượt không báo lệch kiểu.
  - Mọi số tiền trong JSON API đều là **String** (`"50000"`) để JavaScript không bị sai số khi sinh kiểu tự động (`openapi-typescript`).

---

## 6. Nhật ký Code & Giải thích từng tính năng (Chặng 3)

### 6.1. Slice 0 – Walking Skeleton ("Bộ khung chạy được đầu tiên")

#### A. Backend (`D:\BAP\backend`) — Java 21 + Spring Boot 3.5.16 + Spring Modulith 1.4.14
- **[pom.xml](../backend/pom.xml) & Maven Wrapper (`mvnw.cmd`):**
  - Pin cố định Java `21` (`maven.compiler.release=21`) để máy có cài JDK 23 vẫn biên dịch đúng chuẩn Java 21.
  - Tách 2 lớp test: `maven-surefire-plugin` chạy **Unit & Architecture Test** (`*Test.java`, không cần MySQL) và `maven-failsafe-plugin` chạy **Integration Test** (`*IT.java`, nối MySQL `bap_test`).
- **[BapBankingApplication.java](../backend/src/main/java/com/bap/bank/BapBankingApplication.java):** Điểm khởi chạy ứng dụng Spring Boot.
- **[SecurityConfig.java](../backend/src/main/java/com/bap/bank/shared/config/SecurityConfig.java):**
  - Tắt session server (`STATELESS`) và CSRF (vì dùng REST API + JWT, không dùng cookie session).
  - Mở CORS cho React local (`http://localhost:5173`), cho phép header `Authorization`, `Content-Type`, `Idempotency-Key`.
  - Nguyên tắc "mặc định đóng" (*fail-closed*): mọi đường dẫn mới chưa được khai báo đều bị `denyAll()` chặn cho tới khi ta làm Slice 1 (JWT Auth).
- **[GlobalExceptionHandler.java](../backend/src/main/java/com/bap/bank/shared/error/GlobalExceptionHandler.java):** Chuẩn hóa mọi lỗi REST API về khuôn **RFC 9457 `ProblemDetail`** (`application/problem+json`) kèm `errorCode` và `timestamp` UTC, tuyệt đối không lộ stack trace.
- **[SystemInfoController.java](../backend/src/main/java/com/bap/bank/shared/web/SystemInfoController.java):** API công khai `GET /api/v1/system/info` trả về `{ service: "BAP Bank", simulated: true, currency: "VND", serverTimeUtc }` để React kiểm tra kết nối sống tới Backend.
- **[TestDatabaseSafetyGuard.java](../backend/src/main/java/com/bap/bank/shared/config/TestDatabaseSafetyGuard.java):** "Lá chắn an toàn" chạy **trước cả khi Spring tạo connection pool hoặc chạy Flyway** — nếu profile `test` trỏ nhầm vào `bap_dev` hoặc thiếu tham số UTC thì ném `IllegalStateException` dừng ngay lập tức!
- **4 file Flyway Migration (`V1` → `V4`) trong `backend/src/main/resources/db/migration/`:**
  - `V1`: Tạo `user_account`, `customer_profile`.
  - `V2`: Tạo `bank_account`, `ledger_account`, `journal`, `posting`, `balance_projection`, nạp sẵn tài khoản hệ thống `SIMULATED_CASH` và gắn **4 trigger bất biến** (`BEFORE UPDATE`/`BEFORE DELETE` → `SQLSTATE 45000`).
  - `V3`: Tạo `banking_transaction` (kèm `CHECK` tường minh cho `DEPOSIT`/`TRANSFER`/`REVERSAL`) và `idempotency_record` (`utf8mb4_0900_bin`, `expires_at` nullable lúc claim `IN_PROGRESS`, FK nội bộ tới `banking_transaction`).
  - `V4`: Tạo `audit_log` kèm 2 trigger bất biến.
- **3 bộ test nền tảng:**
  - [BapArchitectureTest.java](../backend/src/test/java/com/bap/bank/BapArchitectureTest.java): Chạy **Spring Modulith** + **ArchUnit** (4 test: chống phụ thuộc vòng, cấm Controller gọi Repository, cấm `float`/`double` cho tiền tệ, cấm truy cập `internal` của module khác).
  - [SystemInfoControllerTest.java](../backend/src/test/java/com/bap/bank/SystemInfoControllerTest.java): Test WebMvc cho `/api/v1/system/info`.
  - [MySqlTestDatabaseBaselineIT.java](../backend/src/test/java/com/bap/bank/MySqlTestDatabaseBaselineIT.java): Integration Test trên MySQL `bap_test` thật — kiểm chứng Flyway V1..V4, `SIMULATED_CASH`, quyền `bap_app` bị chặn lỗi `1142`, trigger chặn lỗi `45000`, collation `utf8mb4_0900_bin`, và round-trip `Instant` UTC dưới cả 2 múi giờ JVM (`UTC` và `Asia/Ho_Chi_Minh`)!

#### B. Frontend (`D:\BAP\frontend`) — React 19 + TypeScript + Vite 6 + Material UI 7 + TanStack Query 5
- **[client.ts](../frontend/src/api/client.ts):** Cấu hình Axios kết nối `http://localhost:8080`, hàm `generateIdempotencyKey()` (sinh UUIDv4 mới cho mỗi lần bấm xác nhận), `formatVietnamTime()` (đổi UTC sang giờ Việt Nam `Asia/Ho_Chi_Minh`), và `formatVnd()` (format tiền từ **Decimal String** mà không chuyển sang `number`!).
- **[SimulationBanner.tsx](../frontend/src/components/SimulationBanner.tsx):** Thanh cảnh báo ngân hàng mô phỏng hiển thị xuyên suốt mọi trang.
- **[BackendStatusBadge.tsx](../frontend/src/components/BackendStatusBadge.tsx):** Dùng **TanStack Query** (`useQuery`) gọi `GET /api/v1/system/info` để báo trạng thái kết nối sống với Spring Boot.
- **Hai cổng trong cùng 1 dự án React:** [PortalHomePage.tsx](../frontend/src/pages/PortalHomePage.tsx) (`/`) → [CustomerPortalShell.tsx](../frontend/src/portals/customer/CustomerPortalShell.tsx) (`/customer`) & [BackofficePortalShell.tsx](../frontend/src/portals/backoffice/BackofficePortalShell.tsx) (`/admin`).

#### C. MySQL Setup & CI
- **[mysql-init-local.sql](../scripts/mysql-init-local.sql):** Script chạy 2 bước trong **MySQL Workbench** tạo `bap_dev`, `bap_test` và 2 user tách quyền `bap_migrator` (chạy Flyway) vs `bap_app` (chỉ có quyền tối thiểu khi chạy app).
- **[ci.yml](../.github/workflows/ci.yml):** GitHub Actions chạy MySQL `9.2.0` container + Java 21 (`./mvnw verify`) + Node 24 (`npm ci && npm run typecheck && npm run build`).

---

### 6.2. Slice 1 – Identity & Access, Customer, JWT, RBAC & Security Audit

#### A. Kiến trúc 3 Module đầu tiên (Kiểm chứng tự động bởi Spring Modulith & ArchUnit)
Đồ thị phụ thuộc thực tế trong Slice 1 (hoàn toàn 1 chiều, **0 vòng lặp**):
```text
[customer] ──▶ [identity] ──▶ [audit]
     │              │
     └──▶ [shared :: error / web] ◀──┘
```
- **`audit` (Module lá – `@ApplicationModule(allowedDependencies = {})`):**
  - [AuditFacade.java](../backend/src/main/java/com/bap/bank/audit/AuditFacade.java) & [AuditService.java](../backend/src/main/java/com/bap/bank/audit/internal/application/AuditService.java): Cung cấp 2 hàm có ngữ nghĩa transaction rõ ràng:
    - `recordInCurrentTransaction(...)`: dùng `Propagation.MANDATORY` (bắt buộc chạy chung TX với nghiệp vụ tiền/khóa tài khoản; nếu ghi audit lỗi → rollback toàn bộ).
    - `recordSecurityEvent(...)`: dùng `TransactionTemplate` với `REQUIRES_NEW` và bọc `try/catch` để ghi lại sự kiện `LOGIN_FAILED` / `ACCESS_DENIED_403` mà không làm mất mã lỗi HTTP `401`/`403` ngay cả khi DB audit có sự cố tạm thời.
- **`identity` (`@ApplicationModule(allowedDependencies = {"audit", "shared :: error"})`):**
  - [JwtConfig.java](../backend/src/main/java/com/bap/bank/identity/internal/infrastructure/JwtConfig.java): Dùng `BCryptPasswordEncoder` băm mật khẩu, `NimbusJwtEncoder`/`NimbusJwtDecoder` ký & xác thực token **HS256** (kiểm tra khóa >= 32 byte, `iss = bap-bank`, `aud = bap-api`, `exp` bắt buộc, map claim `roles` thành `ROLE_CUSTOMER`/`ROLE_ADMIN`).
  - [SecurityConfig.java](../backend/src/main/java/com/bap/bank/identity/internal/infrastructure/SecurityConfig.java): Khai báo đường dẫn công khai (`/auth/register`, `/auth/login`, `/system/info`), chặn `/api/v1/admin/**` chỉ cho `ADMIN`, `/api/v1/customers/**` chỉ cho `CUSTOMER`, và gắn `AccessDeniedHandler` tự động ghi `ACCESS_DENIED_403` vào `audit_log` mỗi khi có truy cập trái phép!
  - [IdentityService.java](../backend/src/main/java/com/bap/bank/identity/internal/application/IdentityService.java) & [AuthController.java](../backend/src/main/java/com/bap/bank/identity/internal/web/AuthController.java): Xử lý `POST /api/v1/auth/login` (trả `Cache-Control: no-store` để trình duyệt/proxy không cache JWT) và `GET /api/v1/auth/me`. Khi sai mật khẩu, ghi `LOGIN_FAILED` vào `audit_log` nhưng **tuyệt đối không ghi mật khẩu gốc**.
  - [DefaultAdminBootstrap.java](../backend/src/main/java/com/bap/bank/identity/internal/application/DefaultAdminBootstrap.java): Tự tạo tài khoản `ADMIN` mặc định khi khởi động nếu cấu hình env/local có khai báo và email chưa tồn tại.
- **`customer` (`@ApplicationModule(allowedDependencies = {"identity", "shared :: error", "shared :: web"})`):**
  - [CustomerService.java](../backend/src/main/java/com/bap/bank/customer/internal/application/CustomerService.java): Điều phối `POST /api/v1/auth/register` trong **1 `@Transactional`** (gọi `IdentityFacade.createCustomerUser` rồi lưu `CustomerProfileEntity` — lỗi 1 bên là rollback cả hai!), xử lý `GET/PATCH /api/v1/customers/me`, và `GET /api/v1/admin/customers` (truy vấn trang hồ sơ rồi gọi `IdentityFacade.findUsersByIds` theo lô để lấy email mà không cần SQL `JOIN` xuyên module!).
- **Bộ test thực tế ([Slice1AuthAndCustomerIT.java](../backend/src/test/java/com/bap/bank/Slice1AuthAndCustomerIT.java)):** Chạy HTTP thật trên `bap_test` (MySQL 9.2.0) kiểm chứng đủ 7 kịch bản (đăng ký, trùng email `409`, sai validate `400`, đăng nhập JWT + `/me`, sai mật khẩu `401` + `LOGIN_FAILED` không lộ password, cập nhật hồ sơ, Customer gọi API Admin bị `403` + ghi đúng 1 dòng `ACCESS_DENIED_403`, Admin xem danh sách khách hàng phân trang).

#### B. Frontend Slice 1 (React + TypeScript + Material UI)
- **[AuthContext.tsx](../frontend/src/auth/AuthContext.tsx) & [client.ts](../frontend/src/api/client.ts):** Lưu JWT ngắn hạn trong `sessionStorage`, tự động gắn header `Authorization: Bearer <token>` qua Axios interceptor, tự xác thực lại phiên bằng `GET /api/v1/auth/me` khi reload trang, và dịch mã lỗi `errorCode` chuẩn RFC 9457 sang tiếng Việt thân thiện.
- **Customer Portal (`/customer`):** [CustomerRegisterPage.tsx](../frontend/src/portals/customer/CustomerRegisterPage.tsx), [CustomerLoginPage.tsx](../frontend/src/portals/customer/CustomerLoginPage.tsx), và [CustomerPortalShell.tsx](../frontend/src/portals/customer/CustomerPortalShell.tsx) (xem & sửa hồ sơ thật lưu xuống MySQL).
- **Backoffice Portal (`/admin`):** [AdminLoginPage.tsx](../frontend/src/portals/backoffice/AdminLoginPage.tsx) và [BackofficePortalShell.tsx](../frontend/src/portals/backoffice/BackofficePortalShell.tsx) (bảng danh sách khách hàng có tìm kiếm & phân trang).

---

### 6.3. Slice 2 – Sổ cái kép (`Ledger`), Tài khoản (`Account`), Nạp tiền mô phỏng & `Idempotency-Key`

*(Từ Slice 2 trở đi, toàn bộ chú thích trong cả Java Backend và React Frontend đều viết bằng **tiếng Việt** để bạn mở thẳng file code lên đọc là hiểu ngay!)*

#### A. Đủ 6 Module Release 1 hoạt động đúng sơ đồ 1 chiều (Spring Modulith xác nhận 0 vòng lặp)
- **Module `ledger` (`com.bap.bank.ledger` — module lá):**
  - [LedgerService.java](../backend/src/main/java/com/bap/bank/ledger/internal/application/LedgerService.java):
    - `provisionCustomerAccount(...)`: tạo đồng thời 1 dòng `ledger_account` (`LIABILITY`, `CREDIT`) và 1 dòng `balance_projection = 0` khi khách mở tài khoản mới.
    - `postDeposit(...)`: khóa bi quan `PESSIMISTIC_WRITE` lên đúng dòng `balance_projection` của tài khoản khách (không khóa `SIMULATED_CASH` để tránh kẹt xe), ghi 1 chứng từ `journal` (`DEPOSIT`) + 2 dòng `posting` cân bằng (`DEBIT SIMULATED_CASH` và `CREDIT CUST_ACC`), rồi cộng số dư vào `balance_projection` trong cùng 1 transaction.
    - `reconcileAllBalances()`: đứng trong cùng 1 consistent snapshot, kiểm tra mọi chứng từ đều cân bằng Nợ = Có, không tài khoản khách nào thiếu projection, từng `balance_projection` khớp 100% với `SUM(CREDIT) - SUM(DEBIT)`, và tổng `SIMULATED_CASH` bằng tổng tiền toàn bộ khách hàng!
- **Module `account` (`com.bap.bank.account`):**
  - [AccountService.java](../backend/src/main/java/com/bap/bank/account/internal/application/AccountService.java):
    - `openAccount(...)`: tạo `bank_account` (sinh số tài khoản `BAP...` duy nhất, có vòng lặp retry bên ngoài TX nếu hiếm gặp trùng số tài khoản) và gọi `LedgerFacade.provisionCustomerAccount(...)` trong cùng 1 transaction.
    - `getMyAccount(...)`: lọc thẳng theo `(accountId, customerId)` → nếu người khác cố đoán ID sẽ nhận **`404 Not Found`** (chống lộ ID tồn tại).
    - `updateAccountStatus(...)`: Admin khóa (`FROZEN`) hoặc mở khóa (`ACTIVE`) bắt buộc lấy khóa hàng `FOR UPDATE` trên `bank_account` rồi gọi `AuditFacade.recordInCurrentTransaction(...)` trong cùng TX.
- **Module `transaction` (`com.bap.bank.transaction`):**
  - [DepositAttemptService.java](../backend/src/main/java/com/bap/bank/transaction/internal/application/DepositAttemptService.java): Chạy **trong 1 `@Transactional` duy nhất** theo đúng thứ tự: (1) `INSERT` + `flush()` `idempotency_record` (`IN_PROGRESS`) → (2) Khóa `Account` (`FOR UPDATE`) kiểm tra `ACTIVE` → (3) Ghi `banking_transaction` → (4) Gọi `LedgerFacade.postDeposit(...)` → (5) Ghi `Audit` (`DEPOSIT_COMPLETED`) → (6) Chốt `idempotency_record` thành `COMPLETED` (`expires_at = completed_at + 24h`) rồi `COMMIT`!
  - [DepositService.java](../backend/src/main/java/com/bap/bank/transaction/internal/application/DepositService.java): Nằm **ngoài `@Transactional`** — lo validate số tiền (`1.000 – 50.000.000 VND`), retry hữu hạn khi deadlock/lock timeout (tối đa 3 lần, deadline 2s), và bắt chính xác lỗi trùng khóa `uk_idempotency_scope_key` (MySQL error `1062`) để mở TX đọc mới so `request_hash` rồi replay lại đúng phản hồi `201` ban đầu (hoặc báo `409 Conflict` nếu khác payload/quá hạn 24h)!
  - [AdminDepositController.java](../backend/src/main/java/com/bap/bank/transaction/internal/web/AdminDepositController.java): Dùng `AmountStringDeserializer` chặn cứng không cho truyền JSON number cho `amount`, bắt buộc truyền Decimal String.
- **Bộ test thật trên MySQL 9.2.0 ([Slice2AccountLedgerDepositIT.java](../backend/src/test/java/com/bap/bank/Slice2AccountLedgerDepositIT.java)):** 6 kịch bản test HTTP thật (mở tài khoản + chống IDOR `404`, chặn `CUSTOMER` gọi API Admin `403`, nạp tiền + đối soát sổ cái 100%, bắn **2 luồng song song trùng `Idempotency-Key`** chỉ cộng tiền 1 lần, khóa tài khoản chặn nạp `422` & giải phóng key để sau mở khóa nạp lại được, và chặn số tiền thập phân/ngoài hạn mức).

#### B. Frontend Slice 2 (2 Cổng giao diện sống)
- **Customer Portal ([CustomerPortalShell.tsx](../frontend/src/portals/customer/CustomerPortalShell.tsx)):** Thêm tab **Tài khoản & Số dư** — bấm nút **"Mở tài khoản VND mới"** và xem thẻ tài khoản (số tài khoản `BAP...`, trạng thái `ACTIVE`/`FROZEN`, số dư VND định dạng trực tiếp từ Decimal String).
- **Backoffice Portal ([BackofficePortalShell.tsx](../frontend/src/portals/backoffice/BackofficePortalShell.tsx)):** Thêm tab **Quản lý Tài khoản & Nạp tiền mô phỏng** — lọc theo trạng thái/số tài khoản, hộp thoại **Nạp tiền mô phỏng** (tự sinh UUIDv4 `Idempotency-Key` mới mỗi lần bấm xác nhận) và hộp thoại **Khóa / Mở khóa tài khoản** kèm lý do Audit bắt buộc.
