# Giáo trình Tự học Nghiệp vụ Ngân hàng & Đọc hiểu Code BAP Bank

> **Chủ sở hữu:** Hồ Minh Triết  
> **Phiên bản chia nhỏ theo từng Task tự học (Khuyên đọc!):** Xem mục lục & sơ đồ quy trình ngân hàng đầy đủ tại **[docs/study/00-study-roadmap.md](./study/00-study-roadmap.md)** (gồm đủ **Task 1 → Task 7**, mỗi file là 1 chủ đề ngắn kèm sơ đồ ngân hàng trực quan). File dưới đây là bản tổng hợp liền mạch 1 trang.  
> **Mẹo xem đẹp:** Mở file trong VS Code rồi bấm **`Ctrl + Shift + V`** để xem định dạng bảng, code và sơ đồ Mermaid trực quan!  
> **Cập nhật lần cuối:** 2027-01-02 *(Bao phủ trọn vẹn **Release 1 MVP**: Phase 0–1 và Slice 0 → Slice 4 — chi tiết Slice 3 xem tại [task-06-transfer-and-reversal.md](./study/task-06-transfer-and-reversal.md), chi tiết Slice 4 & Postman xem tại [task-07-history-and-portals.md](./study/task-07-history-and-portals.md))*

---

## Mục lục
1. [Từ điển Song ngữ Anh – Việt (Core Glossary)](#1-từ-điển-song-ngữ-anh--việt-core-glossary)
2. [Bài 1 – Kiến trúc 6 Module Ngân hàng & Cách Giao tiếp](#2-bài-1--kiến-trúc-6-module-ngân-hàng--cách-giao-tiếp)
3. [Bài 2 – Sổ cái kép (Double-entry Ledger), Nạp tiền, Số dư & Hoàn tác](#3-bài-2--sổ-cái-kép-double-entry-ledger-nạp-tiền-số-dư--hoàn-tác)
4. [Bài 3 – Chuyển tiền an toàn (Transaction, Locking, Idempotency & Retry)](#4-bài-3--chuyển-tiền-an-toàn-transaction-locking-idempotency--retry)
5. [Bài 4 – Đăng nhập (JWT), Phân quyền (RBAC), Audit, ERD & API](#5-bài-4--đăng-nhập-jwt-phân-quyền-rbac-audit-erd--api)
6. [Giải phẫu Nghiệp vụ & Đọc hiểu Code thật (Slice 0 → Slice 2)](#6-giải-phẫu-nghiệp-vụ--đọc-hiểu-code-thật-slice-0--slice-2)
7. [Phòng Thực hành: Soi dữ liệu thật trên MySQL Workbench](#7-phòng-thực-hành-soi-dữ-liệu-thật-trên-mysql-workbench)
8. [Ngân hàng 12 Câu hỏi Vấn đáp & Phỏng vấn Java Backend](#8-ngân-hàng-12-câu-hỏi-vấn-đáp--phỏng-vấn-java-backend)

---

## 1. Từ điển Song ngữ Anh – Việt (Core Glossary)

| Tiếng Anh | Tiếng Việt | Giải thích dễ nhớ |
|---|---|---|
| **Modular Monolith** | Khối đơn nhất theo module | Chạy **1 ứng dụng Spring Boot duy nhất** (dễ chạy, dễ debug), nhưng bên trong chia thành **6 phòng/module kín** độc lập. |
| **Package by Feature** | Chia gói theo tính năng | Chia thư mục theo nghiệp vụ (`account/`, `ledger/`, `transaction/`) thay vì dồn hết vào `controller/`, `service/`, `repository/`. |
| **Bounded Context** | Ranh giới miền nghiệp vụ | Phạm vi trách nhiệm rõ ràng của 1 module; không ánh xạ máy móc 1 phòng ban ngân hàng = 1 module code. |
| **Public Facade / API** | Cửa giao tiếp công khai | "Quầy lễ tân" của mỗi module; module khác chỉ được gọi qua đây, cấm chọc vào code `internal/` hay `Repository` bên trong. |
| **Data Ownership** | Quyền sở hữu dữ liệu | Mỗi module tự giữ bảng DB của mình; không tạo khóa ngoại (`Foreign Key`) xuyên module. |
| **Circular Dependency** | Phụ thuộc vòng tròn | Lỗi thiết kế khi Module A gọi B rồi B lại gọi ngược A — **tuyệt đối cấm**, máy kiểm tra bằng Spring Modulith. |
| **Shared Kernel** | Lõi dùng chung tối giản | Thư mục chứa rất ít kiểu dữ liệu thật sự dùng chung (như `BapDomainException`, `PageResponse`); cấm biến thành "thùng rác". |
| **Double-entry Ledger** | Sổ cái kép | Mọi giao dịch tiền đều ghi ít nhất 2 dòng đối ứng sao cho **Tổng Nợ (`DEBIT`) = Tổng Có (`CREDIT`)**. |
| **Journal** | Chứng từ / Bút toán tổng | Đại diện cho 1 lần hạch toán (`DEPOSIT`, `TRANSFER`, `REVERSAL`), gom các dòng `posting` lại với nhau. |
| **Posting** | Dòng định khoản chi tiết | Từng dòng Nợ hoặc Có cụ thể gắn với 1 tài khoản sổ cái và 1 số tiền dương (`> 0`). |
| **Asset / Liability** | Tài sản / Nợ phải trả | Quỹ tiền ngân hàng cầm là **Asset**; tiền khách gửi vào ngân hàng là **Liability** (vì ngân hàng giữ hộ và phải trả khi khách rút). |
| **Debit / Credit** | Ghi Nợ / Ghi Có | **Mẹo nhớ cho tài khoản khách (`LIABILITY`):** `CREDIT` = tiền VÀO (+), `DEBIT` = tiền RA (-). |
| **Immutability** | Tính bất biến | Dòng sổ cái & nhật ký đã ghi thì **cấm sửa (`UPDATE`) và cấm xóa (`DELETE`)** như viết bằng bút bi. |
| **Reversal** | Bút toán hoàn tác / đảo ngược | Cách sửa sai đúng chuẩn ngân hàng: ghi thêm 1 `journal` mới ngược chiều, tham chiếu về `journal` gốc. |
| **Source of Truth** | Nguồn dữ liệu chuẩn cuối cùng | Bảng `posting` trong sổ cái là sự thật gốc đáng tin nhất để tính lại số dư. |
| **Balance Projection** | Bảng số dư tổng hợp | Bảng lưu sẵn số dư hiện tại để đọc tức thì (1ms), luôn cập nhật đồng bộ trong cùng giao dịch ghi sổ cái. |
| **Reconciliation** | Đối soát số dư | Kiểm tra chéo: cộng toàn bộ `posting` từ đầu xem có khớp 100% với `balance_projection` và `SIMULATED_CASH` hay không. |
| **Pessimistic Locking** | Khóa bi quan | Khóa dòng dữ liệu trong MySQL (`SELECT ... FOR UPDATE`) để 2 giao dịch chạy cùng tích tắc không trừ lố tiền. |
| **Deadlock** | Khóa chết | Giao dịch 1 chờ Giao dịch 2 mở khóa, còn Giao dịch 2 lại chờ Giao dịch 1 — tránh bằng cách luôn khóa theo `account_id` tăng dần. |
| **Idempotency** | Tính lũy đẳng (Chống trừ trùng) | Gửi cùng 1 lệnh nhiều lần (do lag mạng/bấm đúp) với cùng `Idempotency-Key` chỉ xử lý tiền đúng **1 lần**. |
| **Audit Log** | Nhật ký kiểm toán | "Camera an ninh" ghi lại ai làm gì, lúc nào, thành công hay bị chặn. |
| **IDOR** | Lỗ hổng truy cập tài nguyên người khác | Ví dụ Khách A đổi URL `/accounts/1` thành `/accounts/2` để xem trộm tiền của Khách B — Backend phải lọc theo chủ sở hữu để chặn. |
| **RBAC** | Phân quyền theo vai trò | Kiểm soát ai được gọi API nào dựa trên vai trò (`CUSTOMER` vs `ADMIN`). |
| **RFC 9457 Problem Details** | Chuẩn JSON báo lỗi REST API | Mọi lỗi Backend đều trả về cùng 1 khuôn JSON (`status`, `title`, `detail`, `errorCode`, `timestamp`). |
| **Ambiguous Commit** | Trạng thái commit mơ hồ | Rớt mạng đúng tích tắc DB đang lưu tiền — app không biết DB đã lưu chưa nên phải tra cứu lại theo `Idempotency-Key` trước khi thử lại. |
| **Scalar Lookup** | Truy vấn lấy giá trị đơn không nạp Entity | Chỉ lấy đúng 1 con số `id` từ MySQL để Hibernate không lưu bản sao cũ vào bộ nhớ đệm (L1 Cache) trước khi khóa. |
| **Least Privilege** | Nguyên tắc quyền tối thiểu | Tài khoản DB chạy app (`bap_app`) chỉ được cấp đúng quyền cần thiết trên từng bảng, tuyệt đối không dùng `root`. |

---

## 2. Bài 1 – Kiến trúc 6 Module Ngân hàng & Cách Giao tiếp

### 2.1. Tại sao chia theo Tính năng (`Package by Feature`) thay vì theo Tầng?
Thay vì nhét tất cả vào `controller/`, `service/`, `repository/` chung toàn dự án (dễ rối khi phình to), BAP chia **1 ứng dụng Spring Boot duy nhất** thành **6 phòng kín độc lập**:

```text
com.bap.bank
├── identity/      (Phòng 1: Đăng nhập, JWT & Phân quyền)
├── customer/      (Phòng 2: Hồ sơ khách hàng)
├── account/       (Phòng 3: Tài khoản ngân hàng & trạng thái ACTIVE/FROZEN)
├── transaction/   (Phòng 4: Điều phối giao dịch, Hạn mức & Idempotency)
├── ledger/        (Phòng 5: Sổ cái kép & Bảng số dư)
├── audit/         (Phòng 6: Camera an ninh / Nhật ký kiểm toán)
└── shared/        (Lõi tối giản: chuẩn lỗi RFC 9457, PageResponse, Guard DB test)
```

### 2.2. Sơ đồ phụ thuộc 1 chiều (Zero Circular Dependency)

```mermaid
flowchart TD
    TX["transaction (Điều phối giao dịch)"]
    ACC["account (Tài khoản thanh toán)"]
    CUS["customer (Hồ sơ khách hàng)"]
    IDN["identity (Đăng nhập & JWT)"]
    LDG["ledger (Sổ cái kép & Số dư)"]
    AUD["audit (Nhật ký kiểm toán)"]

    TX --> ACC
    TX --> LDG
    TX --> AUD

    ACC --> CUS
    ACC --> LDG
    ACC --> AUD

    CUS --> IDN
    IDN --> AUD
```

### 2.3. 3 Luật vàng được máy tự kiểm tra bằng `Spring Modulith` + `ArchUnit`
1. **Closed Module & Public Facade:** Chỉ gọi nhau qua `*Facade` ở thư mục gốc module, **cấm** gọi vào `..internal..` hay `*Repository` của module khác.
2. **Không nối Foreign Key xuyên module:** Chỉ nối FK bên trong cùng 1 module (như trong `ledger` hoặc `transaction`); tham chiếu liên module kiểm tra qua Facade trong cùng DB transaction.
3. **Không dùng `float`/`double` cho tiền tệ:** ArchUnit chặn cứng ngay lúc build nếu có trường tiền tệ dùng `float`/`double`.

---

## 3. Bài 2 – Sổ cái kép (Double-entry Ledger), Nạp tiền, Số dư & Hoàn tác

### 3.1. Bí kíp phân biệt `DEBIT` (Nợ) và `CREDIT` (Có)

| Loại tài khoản sổ cái | Ví dụ trong BAP Bank | Bản chất kinh tế | Khi **DEBIT (Nợ)** | Khi **CREDIT (Có)** |
|---|---|---|---|---|
| **`ASSET`** *(Tài sản ngân hàng)* | `SIMULATED_CASH` *(Quỹ tiền mô phỏng)* | Tiền quỹ ngân hàng nắm giữ | **Tăng (+)** | **Giảm (-)** |
| **`LIABILITY`** *(Nợ phải trả)* | `CUST_ACC_<id>` *(Tiền gửi của An, Bình)* | Tiền khách gửi — ngân hàng giữ hộ | **Giảm (-)** | **Tăng (+)** |

> **Mẹo nhớ 1 câu:** Với tài khoản của **khách hàng (`LIABILITY`)**, **`CREDIT` (Ghi Có) = Tiền VÀO (+)**, **`DEBIT` (Ghi Nợ) = Tiền RA (-)**!

### 3.2. Ví dụ số liệu thực tế 3 giao dịch liên tiếp
1. **Admin nạp mô phỏng `100.000đ` cho An (`DEPOSIT`):**
   - `DEBIT SIMULATED_CASH` `100.000` *(Quỹ mô phỏng +100k)*
   - `CREDIT CUST_ACC_AN` `100.000` *(Số dư An → `100.000đ`)*
   - Tổng Nợ `100.000` = Tổng Có `100.000` ✅
2. **An chuyển `40.000đ` cho Bình (`TRANSFER`):**
   - `DEBIT CUST_ACC_AN` `40.000` *(Số dư An → `60.000đ`)*
   - `CREDIT CUST_ACC_BINH` `40.000` *(Số dư Bình → `40.000đ`)*
   - Tổng Nợ `40.000` = Tổng Có `40.000` ✅
3. **Hoàn tác giao dịch trên (`REVERSAL` – Backend + IT trong R1):**
   - **Không xóa dòng cũ!** Ghi thêm chứng từ mới đảo chiều `DEBIT CUST_ACC_BINH 40.000` / `CREDIT CUST_ACC_AN 40.000`, gắn `UNIQUE(reversal_of_journal_id)` để chỉ hoàn tác 1 lần, và từ chối nếu Bình không đủ tiền hoặc tài khoản đang `FROZEN`.

### 3.3. Bảo vệ bất biến 3 lớp ở Release 1
1. **Lớp 1 (Code):** Chỉ duy nhất module `Ledger` được ghi sổ (`Application Single Writer`).
2. **Lớp 2 (Quyền MySQL):** Tài khoản chạy app `bap_app` chỉ có quyền **`SELECT, INSERT`** trên `journal`, `posting`, `audit_log` *(riêng `balance_projection` có `UPDATE`)*.
3. **Lớp 3 (DB Trigger):** Gắn `BEFORE UPDATE` & `BEFORE DELETE` trigger báo lỗi `SQLSTATE '45000'` trên `journal`, `posting`, `audit_log`.

---

## 4. Bài 3 – Chuyển tiền an toàn (Transaction, Locking, Idempotency & Retry)

1. **Khóa bi quan theo thứ tự `Account → Ledger` theo `account_id` tăng dần:** Nếu An (`id = 5`) chuyển cho Bình (`id = 2`), luôn khóa `id = 2` trước rồi mới khóa `id = 5` bằng 2 truy vấn `SELECT ... FOR UPDATE` riêng rẽ → triệt tiêu **Deadlock** chéo tài khoản!
2. **Chống bấm đúp (`Idempotency-Key`):**
   - Lưu `UNIQUE(principal_id, operation, idempotency_key)` (collation `utf8mb4_0900_bin` phân biệt hoa thường).
   - Đặt chỗ `IN_PROGRESS` (`flush()` ngay) **trước khi** khóa tài khoản → nếu request trùng đến song song sẽ chờ ở MySQL unique index → sau khi request 1 commit, request 2 bắt lỗi `1062`, mở phiên đọc mới so `request_hash`: khớp payload thì trả lại kết quả `201` cũ, khác payload trả `409 IDEMPOTENCY_KEY_CONFLICT`, quá hạn 24h trả `409 IDEMPOTENCY_KEY_EXPIRED`.
   - Lỗi nghiệp vụ (`INSUFFICIENT_FUNDS`, `ACCOUNT_FROZEN`) thì **rollback và giải phóng key**; Frontend phải sinh UUIDv4 mới cho mỗi lần người dùng bấm nút Xác nhận mới.
3. **Retry Deadlock đặt NGOÀI `@Transactional`:** Tối đa 3 lần thử, nghỉ 50ms / 150ms có độ trễ ngẫu nhiên (*jitter ±30%*), tổng deadline 2 giây — mỗi lần thử lại là một DB transaction và bộ nhớ Hibernate mới sạch hoàn toàn!

---

## 5. Bài 4 – Đăng nhập (JWT), Phân quyền (RBAC), Audit, ERD & API

- **Xác thực JWT (HS256, hạn 30 phút):** Mật khẩu băm bằng `BCrypt`; đăng nhập thành công cấp Bearer JWT chứa `sub` (`userId`), `email`, `roles` (`ROLE_CUSTOMER` hoặc `ROLE_ADMIN`), `iss = bap-bank`, `aud = bap-api`, `exp`.
- **Phân quyền 2 lớp:**
  - *Lớp Role (`RBAC`):* `/api/v1/admin/**` chỉ cho `ADMIN`; `/api/v1/customers/**` và `/api/v1/accounts/**` chỉ cho `CUSTOMER`. Sai vai trò → `403 ACCESS_DENIED` + ghi `ACCESS_DENIED_403` vào `audit_log`.
  - *Lớp Chủ sở hữu (Chống `IDOR`):* Khách A xem chi tiết tài khoản/giao dịch của Khách B → trả **`404 Not Found`** (không để lộ ID có tồn tại hay không!).
- **Tiền tệ & Thời gian trên API:** Mọi số tiền JSON là **String** (`"150000"`); mọi mốc thời gian lưu **UTC** (`DATETIME(6)`), Frontend đổi sang giờ Việt Nam **`Asia/Ho_Chi_Minh`**.

---

## 6. Giải phẫu Nghiệp vụ & Đọc hiểu Code thật (Slice 0 → Slice 2)

### 6.1. Slice 0 – Vì sao Database của BAP Bank nhìn "lạ" hơn đồ án đại học?

| Khía cạnh | Kiểu đồ án sinh viên thường làm | Kiểu BAP Bank / Doanh nghiệp thật | Vì sao làm vậy? |
|---|---|---|---|
| **Số lượng DB** | 1 DB chung | 2 DB tách biệt: **`bap_dev`** & **`bap_test`** | Bài test tự động chạy trên `bap_test`, không bao giờ phá dữ liệu dev; [TestDatabaseSafetyGuard.java](../backend/src/main/java/com/bap/bank/shared/config/TestDatabaseSafetyGuard.java) chặn cứng nếu test trỏ nhầm vào `bap_dev`. |
| **Tài khoản MySQL** | Dùng luôn `root` | Tách **`bap_migrator`** (thợ xây bảng) & **`bap_app`** (nhân viên chạy app) | Nguyên tắc *Least Privilege*: lỡ code có bug hay bị tấn công, `bap_app` cũng không thể `DROP TABLE` hay `UPDATE`/`DELETE` sổ cái `journal`/`posting`/`audit_log`. |
| **Tạo bảng** | `ddl-auto: update` | **Flyway `V1..V4`** + `ddl-auto: validate` | Flyway là "Git cho Database" — quản lý lịch sử bảng, `CHECK`, `TRIGGER` chuẩn xác; Hibernate chỉ đứng kiểm tra Entity có khớp SQL hay không. *(Lưu ý: không sửa file `V1..V4` đã chạy vì sẽ lệch mã băm checksum của Flyway!)* |
| **Khóa ngoại** | Nối FK chằng chịt mọi bảng | Chỉ nối FK **nội bộ trong cùng module** | Giữ 6 module tách rời nhau theo Modular Monolith; tham chiếu liên module kiểm tra bằng Facade trong cùng transaction. |

---

### 6.2. Slice 1 – Luồng Đăng ký, Đăng nhập & Camera Kiểm toán

```mermaid
sequenceDiagram
    actor User as Khách hàng (React)
    participant CusCtrl as CustomerRegistrationController
    participant CusSvc as CustomerService (@Transactional)
    participant IdnFac as IdentityFacade
    participant DB as MySQL (bap_dev)

    User->>CusCtrl: POST /api/v1/auth/register {email, password, fullName}
    CusCtrl->>CusSvc: register(request)
    CusSvc->>IdnFac: createCustomerUser(email, password)
    IdnFac->>DB: INSERT user_account (BCrypt hash, ROLE_CUSTOMER)
    CusSvc->>DB: INSERT customer_profile (user_id, full_name)
    Note over CusSvc,DB: Cả 2 bảng cùng COMMIT — lỗi 1 bên là Rollback sạch!
    CusCtrl-->>User: 201 Created {userId, customerId, email, role}
```

**3 điểm sáng trong code Slice 1 bạn nên mở đọc ngay:**
1. **[CustomerService.java](../backend/src/main/java/com/bap/bank/customer/internal/application/CustomerService.java) (`listCustomers`):** Khi Admin xem danh sách khách hàng, `customer` **không JOIN trực tiếp** bảng `user_account` của `identity` (vì sai luật Data Ownership). Thay vào đó nó lấy danh sách `userId` của trang hiện tại rồi gọi 1 lần `identities.findUsersByIds(...)` để lấy email theo lô (vừa giữ kín module vừa tránh lỗi N+1 query!).
2. **[SecurityConfig.java](../backend/src/main/java/com/bap/bank/identity/internal/infrastructure/SecurityConfig.java):** Vì Spring Security chạy **trước** Controller, nên khi bị lỗi `401` hoặc `403`, `GlobalExceptionHandler` chưa chạy tới. Ta gắn `ProblemDetailJacksonMixin` trực tiếp vào `authenticationEntryPoint` và `accessDeniedHandler` để JSON lỗi trả về vẫn khớp 100% chuẩn RFC 9457, đồng thời ghi `ACCESS_DENIED_403` vào `audit_log` đúng 1 lần!
3. **[AuditService.java](../backend/src/main/java/com/bap/bank/audit/internal/application/AuditService.java):**
   - `recordInCurrentTransaction(...)` dùng `Propagation.MANDATORY` → bắt buộc gắn chung số phận với giao dịch tiền/khóa tài khoản.
   - `recordSecurityEvent(...)` dùng `TransactionTemplate` với `REQUIRES_NEW` bọc trong `try/catch` → khi đăng nhập sai (`401`) hay bị chặn (`403`), dấu vết vẫn lưu thành công, và kể cả DB audit lỗi tạm thời cũng không làm hỏng mã HTTP `401`/`403` trả về cho người dùng.

---

### 6.3. Slice 2 – Giải phẫu trọn vẹn Luồng Mở Tài khoản & Nạp Tiền Mô Phỏng

#### A. Luồng Mở Tài khoản ([AccountService.java](../backend/src/main/java/com/bap/bank/account/internal/application/AccountService.java))
Khi Khách hàng bấm **"Mở tài khoản VND mới"**:
```java
// Trong AccountService.openAccount(Long userId):
Long customerId = customers.findCustomerIdByUserId(userId); // 1. Hỏi module Customer
account = accounts.saveAndFlush(new BankAccountEntity(customerId, accountNumber)); // 2. Lưu bank_account
ledger.provisionCustomerAccount(account.getId()); // 3. Gọi Ledger tạo ledger_account + balance_projection = 0
```
- **Tại sao `AccountController` có vòng lặp `for (attempt = 1..3)`?** Vì số tài khoản `BAP` + 10 chữ số sinh ngẫu nhiên; nếu cực hiếm gặp trùng mã `1062` (MySQL duplicate key), transaction bên trong `AccountService` sẽ rollback sạch, rồi Controller mới thử sinh số khác ở một transaction mới tinh!
- **Tại sao `getMyAccount` lại dùng `findByIdAndCustomerId(accountId, customerId)`?** Để chống **IDOR** ngay từ câu SQL: nếu Khách A cố mở `/api/v1/accounts/99` của Khách B, câu query không trả về dòng nào và API báo **`404 Not Found`** (không cho kẻ tấn công biết tài khoản #99 có tồn tại hay không).
- **Tại sao `updateAccountStatus` (Admin Khóa/Mở khóa) phải dùng `requireAccountForUpdate(accountId)`?** Để dùng chung hàng đợi khóa `SELECT ... FOR UPDATE` với giao dịch tiền! Nếu lệnh nạp/chuyển đang chạy dở thì lệnh Khóa phải chờ xong mới khóa; ngược lại nếu lệnh Khóa đã commit trước thì lệnh nạp tiền lập tức nhìn thấy trạng thái `FROZEN` và từ chối `422 ACCOUNT_FROZEN`.

#### B. Sơ đồ tuần tự 6 bước Nạp tiền mô phỏng (`POST /api/v1/admin/transactions/deposits`)

```mermaid
sequenceDiagram
    actor Admin as Admin (Backoffice React)
    participant Ctrl as AdminDepositController
    participant Svc as DepositService (Ngoài TX)
    participant Att as DepositAttemptService (@Transactional)
    participant Acc as AccountFacade
    participant Ldg as LedgerFacade
    participant Aud as AuditFacade

    Admin->>Ctrl: POST /admin/transactions/deposits + Header Idempotency-Key (UUIDv4)
    Ctrl->>Svc: deposit(...) [Validate amount, limits, Idempotency-Key]
    Svc->>Att: execute(...) [Mở TX mới, timeout 2s]
    Att->>Att: 1. INSERT + flush idempotency_record (IN_PROGRESS)
    Att->>Acc: 2. lockAccountForUpdate(targetAccountId) [FOR UPDATE]
    Acc-->>Att: Kiểm tra status == ACTIVE (nếu FROZEN -> Rollback & mở lại key!)
    Att->>Att: 3. INSERT + flush banking_transaction (DEPOSIT)
    Att->>Ldg: 4. postDeposit(txId, targetAccountId, amount)
    Note over Ldg: Khóa balance_projection khách -> Ghi journal + 2 posting cân bằng -> Cộng số dư
    Att->>Aud: 5. recordInCurrentTransaction(DEPOSIT_COMPLETED)
    Att->>Att: 6. Cập nhật idempotency_record -> COMPLETED (lưu snapshot JSON + hạn 24h)
    Att-->>Svc: COMMIT toàn bộ 6 bước cùng lúc!
    Svc-->>Admin: 201 Created {transactionId, referenceCode, targetBalanceAfter}
```

#### C. Đọc hiểu 4 "mánh khóe chuyên nghiệp" trong code Slice 2

1. **Chặn JSON Number ngay ở cửa Controller ([AdminDepositController.java](../backend/src/main/java/com/bap/bank/transaction/internal/web/AdminDepositController.java)):**
   ```java
   if (!parser.hasToken(JsonToken.VALUE_STRING)) {
       return context.reportInputMismatch(String.class, "Amount must be a JSON string.");
   }
   ```
   Bình thường Jackson tự động ép số `150000` thành chuỗi `"150000"`. Ta viết `AmountStringDeserializer` để **từ chối thẳng tay** nếu client gửi JSON number, ép chuẩn Decimal String 100%!

2. **Tách `DepositService` (ngoài TX) và `DepositAttemptService` (trong TX) ([DepositService.java](../backend/src/main/java/com/bap/bank/transaction/internal/application/DepositService.java)):**
   - Nếu đặt vòng lặp `try/catch` ngay trong cùng 1 method `@Transactional`, khi MySQL báo lỗi trùng khóa `1062` hay Deadlock `1213`, transaction đó đã hỏng (`rollback-only`) và không thể đọc/thử lại được nữa!
   - Vì `DepositService` gọi sang bean khác (`DepositAttemptService.execute` có `Propagation.REQUIRES_NEW`), mỗi khi `execute` lỗi, transaction lỗi sẽ rollback gọn gàng hoàn toàn. Sau đó `DepositService.classifyFailure(...)` kiểm tra tận gốc chuỗi `SQLException`:
     - Nếu là lỗi `1062` của đúng `uk_idempotency_scope_key` → mở `replayTransaction` đọc kết quả `COMPLETED` đã lưu, so sánh `requestHash`, rồi trả lại y nguyên biên lai `201` ban đầu!
     - Nếu là lỗi `1213` (Deadlock) hoặc `1205` (Lock Wait Timeout) → nghỉ `50ms`/`150ms` kèm dao động ngẫu nhiên `±30%` (*jitter*) rồi thử lại tối đa 3 lần trong ngân sách 2 giây!

3. **Không khóa nóng `SIMULATED_CASH` trong [LedgerService.java](../backend/src/main/java/com/bap/bank/ledger/internal/application/LedgerService.java):**
   - Trong `postDeposit`, ta chỉ khóa `balances.findByLedgerAccountIdForUpdate(target.getId())` (tài khoản khách), **không** tạo/khóa dòng số dư cho `SIMULATED_CASH`. Nhờ vậy 10 Admin nạp tiền cho 10 khách khác nhau cùng lúc sẽ chạy song song mượt mà không đứng xếp hàng chờ nhau!
   - Và khi chạy `reconcileAllBalances()`, ta đặt `@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ, propagation = Propagation.REQUIRES_NEW)` để MySQL chụp đúng **1 ảnh chụp dữ liệu cố định (consistent snapshot)** — nhờ đó giao dịch mới commit chen ngang sẽ không gây báo lệch giả!

4. **Frontend sinh `Idempotency-Key` mới cho mỗi lần bấm Xác nhận ([BackofficePortalShell.tsx](../frontend/src/portals/backoffice/BackofficePortalShell.tsx)):**
   - Bên trong `depositMutation`, mỗi khi Admin bấm nút **"Xác nhận nạp tiền"**, hàm `generateIdempotencyKey()` (`crypto.randomUUID()`) sinh một UUIDv4 mới và gửi trong header `Idempotency-Key`.

---

## 7. Phòng Thực hành: Soi dữ liệu thật trên MySQL Workbench

Hãy bật **Backend (`8080` trong IntelliJ)** và **Frontend (`5173` trong VS Code)**, vào `http://localhost:5173` làm thử 4 thao tác:
1. Đăng ký 1 Khách hàng mới (ví dụ `an@test.local`) → Đăng nhập Cổng Khách Hàng → bấm **"Mở tài khoản VND mới"**.
2. Thử đăng nhập sai mật khẩu 1 lần (để xem `audit_log` tự bắt lỗi `LOGIN_FAILED`).
3. Đăng nhập Cổng Quản Trị (`admin@bapbank.local` / `Admin@Local2026`) → bấm **"Nạp tiền"** `500000` VND cho tài khoản của An.
4. Thử bấm **"Khóa"** rồi **"Mở khóa"** tài khoản của An.

Sau đó mở **MySQL Workbench** chạy từng câu SQL dưới đây trên `bap_dev` để thấy tận mắt hệ thống ngân hàng vận hành ra sao!

```sql
USE bap_dev;

-- 1. Xem tài khoản đăng nhập (mật khẩu đã băm BCrypt) và hồ sơ khách hàng
SELECT id, email, role, status, created_at FROM user_account;
SELECT id, user_id, full_name, phone_number FROM customer_profile;

-- 2. Xem tài khoản ngân hàng (Account) nối logic với Sổ cái & Số dư (Ledger)
SELECT ba.id AS bank_account_id, ba.account_number, ba.status,
       la.id AS ledger_account_id, la.code, la.account_type,
       bp.balance AS projected_balance_vnd
FROM bank_account ba
JOIN ledger_account la ON la.bank_account_id = ba.id
JOIN balance_projection bp ON bp.ledger_account_id = la.id;

-- 3. Xem Sổ cái kép (Journal + Posting): kiểm tra từng chứng từ luôn có Nợ = Có!
SELECT j.id AS journal_id, j.journal_type, j.business_tx_id, j.posted_at,
       p.line_no, la.code AS ledger_code, la.account_type, p.side, p.amount
FROM journal j
JOIN posting p ON p.journal_id = j.id
JOIN ledger_account la ON la.id = p.ledger_account_id
ORDER BY j.id, p.line_no;

-- 4. Tự chạy Đối soát (Reconciliation): so sánh Balance Projection với tổng Posting!
SELECT la.code,
       bp.balance AS projection_vnd,
       COALESCE(SUM(CASE WHEN p.side = 'CREDIT' THEN p.amount ELSE -p.amount END), 0) AS ledger_sum_vnd,
       (bp.balance - COALESCE(SUM(CASE WHEN p.side = 'CREDIT' THEN p.amount ELSE -p.amount END), 0)) AS drift_vnd
FROM ledger_account la
JOIN balance_projection bp ON bp.ledger_account_id = la.id
LEFT JOIN posting p ON p.ledger_account_id = la.id
WHERE la.owner_type = 'CUSTOMER'
GROUP BY la.id, la.code, bp.balance;
-- Nếu cột drift_vnd = 0 ở mọi dòng => Sổ cái khớp 100%!

-- 5. Xem bản ghi chống bấm đúp (Idempotency-Key + SHA-256 hash + hạn 24h UTC)
SELECT id, principal_id, operation, idempotency_key, status,
       transaction_id, response_status, completed_at, expires_at
FROM idempotency_record
ORDER BY id DESC;

-- 6. Xem Camera Kiểm toán (Audit Log): thấy DEPOSIT_COMPLETED, LOGIN_FAILED, ACCOUNT_FROZEN...
SELECT id, actor_user_id, actor_role, action, target_type, target_id,
       outcome, metadata_json, occurred_at
FROM audit_log
ORDER BY id DESC;

-- 7. Thử "tấn công sửa lén sổ cái" (phải bị Trigger chặn đứng với lỗi 45000!):
-- UPDATE posting SET amount = 999999999 WHERE id = 1;
```

---

## 8. Ngân hàng 12 Câu hỏi Vấn đáp & Phỏng vấn Java Backend

*(Dùng để ôn bảo vệ đồ án hoặc phỏng vấn vị trí Fresher / Junior Java Spring Boot)*

1. **Hỏi: Tại sao bạn chọn Modular Monolith (Spring Modulith) thay vì Microservices?**
   - **Trả lời:** Microservices kéo theo chi phí vận hành lớn (mạng phân tán, distributed transaction, Saga, đồng bộ schema) không cần thiết cho MVP cá nhân. Modular Monolith giữ được **1 Local DB Transaction chuẩn ACID** cho giao dịch tiền, nhưng vẫn ép ranh giới module đóng, không vòng lặp và sở hữu dữ liệu độc lập bằng **Spring Modulith + ArchUnit** — sẵn sàng tách dịch vụ khi quy mô lớn lên.

2. **Hỏi: Tại sao bạn KHÔNG tạo Foreign Key giữa bảng `bank_account` và `customer_profile`?**
   - **Trả lời:** Vì chúng thuộc 2 module khác nhau (`Account` và `Customer`). Nếu nối FK xuyên module trong MySQL, hai module bị trói chặt thứ tự migration, dễ phát sinh khóa bảng chéo khi kiểm tra FK và không thể tách database về sau. Thay vào đó, ta chỉ dùng FK nội bộ trong cùng module (ví dụ trong `Ledger`) và kiểm tra tham chiếu liên module qua **Public Facade** trong cùng transaction.

3. **Hỏi: Vì sao cấm dùng `float`/`double` cho tiền tệ, và vì sao API JSON cũng truyền tiền dạng `String`?**
   - **Trả lời:** `float`/`double` lưu theo chuẩn nhị phân IEEE-754 nên dễ sai số làm tròn (ví dụ `0.1 + 0.2 != 0.3`). Trong Java ta dùng `BigDecimal`, trong MySQL dùng `DECIMAL(19,0)` cho VND. Còn trên JSON API, JavaScript chỉ có 1 kiểu `Number` (64-bit float, mất độ chính xác vượt quá $2^{53}-1$), nên truyền **Decimal String** (`"500000"`) kèm `AmountStringDeserializer` chặn JSON number để bảo toàn chính xác tuyệt đối từ Backend tới Frontend.

4. **Hỏi: Sổ cái kép (`Double-entry Ledger`) là gì? Tại sao tài khoản tiền gửi của khách lại mang loại `LIABILITY` (Nợ phải trả)?**
   - **Trả lời:** Sổ cái kép yêu cầu mọi biến động tiền đều ghi ít nhất 2 dòng đối ứng với tổng Nợ (`DEBIT`) bằng tổng Có (`CREDIT`) và bất biến (cấm `UPDATE`/`DELETE`). Đứng ở góc nhìn kế toán của **ngân hàng**, tiền khách gửi vào là số tiền ngân hàng đang giữ hộ và có nghĩa vụ hoàn trả khi khách rút, nên đó là **Nợ phải trả (`LIABILITY`)** — tăng ở bên **Có (`CREDIT`)** và giảm ở bên **Nợ (`DEBIT`)**.

5. **Hỏi: Nếu `posting` là nguồn dữ liệu chuẩn (*Source of Truth*), sao còn tạo thêm bảng `balance_projection`?**
   - **Trả lời:** Nếu mỗi lần kiểm tra số dư đều phải `SUM` toàn bộ bảng `posting` (có thể hàng triệu dòng) thì sẽ rất chậm. Ta dùng `balance_projection` do chính module `Ledger` sở hữu và cập nhật **đồng bộ trong cùng transaction** với `posting` để đọc trong 1ms, đồng thời kiểm chứng không bị lệch bằng hàm đối soát `reconcileAllBalances()` trong snapshot `REPEATABLE READ`.

6. **Hỏi: Làm sao bạn đảm bảo sổ cái không bị sửa hay xóa dữ liệu cũ?**
   - **Trả lời:** Dùng phòng thủ **3 lớp**: (1) Tầng ứng dụng chỉ có duy nhất `LedgerFacade` được ghi (ép bằng Spring Modulith & ArchUnit); (2) Tầng phân quyền MySQL chỉ cấp `SELECT, INSERT` cho user runtime `bap_app` trên `journal`/`posting`/`audit_log`; (3) Tầng DB Trigger gắn `BEFORE UPDATE` & `BEFORE DELETE` phát lỗi `SQLSTATE '45000'` chặn kể cả user có quyền DML cao hơn. Khi cần sửa sai nghiệp vụ, dùng bút toán đảo ngược (**Reversal**).

7. **Hỏi: Nếu Admin bấm đúp nút "Nạp tiền" 2 lần cùng tích tắc, hệ thống của bạn chống cộng tiền 2 lần ra sao?**
   - **Trả lời:** Dùng `Idempotency-Key` với `UNIQUE(principal_id, operation, idempotency_key)` (collation `utf8mb4_0900_bin`). Request đầu `INSERT + flush` dòng `IN_PROGRESS` **trước khi khóa tài khoản**; request thứ 2 trùng key bị MySQL chặn chờ tại unique index. Khi request đầu commit, request 2 nhận lỗi `1062` đúng constraint `uk_idempotency_scope_key`, thoát transaction lỗi, mở transaction đọc mới kiểm tra `request_hash` (trả `409` nếu khác payload hoặc hết hạn 24h) và phát lại đúng kết quả `201` đã lưu.

8. **Hỏi: Tại sao vòng lặp retry deadlock và bắt lỗi trùng `Idempotency-Key` trong `DepositService` phải đặt NGOÀI `@Transactional`?**
   - **Trả lời:** Vì khi xảy ra `SQLException` (như `1062` duplicate key hay `1213` deadlock), transaction hiện tại và Hibernate PersistenceContext đã bị đánh dấu `rollback-only` và chứa trạng thái bẩn. Đặt lớp điều phối ở ngoài giúp transaction lỗi rollback sạch hoàn toàn trước khi mở một `REQUIRES_NEW` transaction mới để đọc replay hoặc retry!

9. **Hỏi: Tại sao `AuditService` phải có 2 phương thức với `Propagation.MANDATORY` và `Propagation.REQUIRES_NEW`?**
   - **Trả lời:** Với giao dịch tài chính (`DEPOSIT_COMPLETED`) và thao tác khóa tài khoản (`ACCOUNT_FROZEN`), Audit **phải cùng sống cùng chết** với nghiệp vụ nên dùng `MANDATORY` (lỗi audit sẽ rollback luôn tiền). Ngược lại, với lỗi bảo mật (`LOGIN_FAILED`, `ACCESS_DENIED_403`), request bị từ chối trả về `401`/`403` nên phải dùng `REQUIRES_NEW` chạy độc lập sau khi từ chối để vẫn lưu được dấu vết an ninh.

10. **Hỏi: Tại sao lưu mốc thời gian theo UTC trong MySQL (`DATETIME(6)`) mà không lưu thẳng giờ Việt Nam?**
    - **Trả lời:** Lưu UTC chuẩn hóa 1 trục thời gian duy nhất không phụ thuộc múi giờ máy chủ (local Windows `Asia/Ho_Chi_Minh` hay GitHub Actions `UTC`), tránh lệch giờ hoặc lỗi DST, và dùng `DATETIME(6)` thay vì `TIMESTAMP` để không vướng giới hạn năm 2038 của MySQL. Ta đã có bài test `MySqlTestDatabaseBaselineIT` tự đổi JVM sang cả `UTC` lẫn `Asia/Ho_Chi_Minh` để chứng minh dữ liệu lưu thô không bao giờ bị lệch.

11. **Hỏi: Bạn phòng chống lỗ hổng IDOR như thế nào, và vì sao trả `404` thay vì `403` khi Khách A xem chi tiết tài khoản Khách B?**
    - **Trả lời:** Không bao giờ tin `customerId` từ client gửi lên — luôn lấy `userId` từ JWT đã xác thực chữ ký, suy ra `customerId`, rồi lọc trực tiếp trong câu query (`findByIdAndCustomerId`). Trả `404 Not Found` cho truy vấn chi tiết ngoài phạm vi sở hữu giúp **chống dò đoán ID tồn tại (*anti-enumeration*)**, trong khi vẫn trả `403 Forbidden` + ghi Audit `ACCESS_DENIED_403` khi sai Role (ví dụ Customer gọi API `/admin/**`).

12. **Hỏi: Tại sao không dùng `spring.jpa.hibernate.ddl-auto=update` và không dùng tài khoản `root` để chạy Spring Boot?**
    - **Trả lời:** `ddl-auto: update` không quản lý được phiên bản schema, không tạo được `TRIGGER`/`CHECK` phức tạp và dễ phá dữ liệu thật — thay bằng **Flyway** + `ddl-auto: validate`. Còn việc tách `bap_migrator` (chạy migration) và `bap_app` (chạy app với quyền tối thiểu từng bảng) giúp thu hẹp tối đa bán kính thiệt hại (*blast radius*) nếu ứng dụng có lỗ hổng.
