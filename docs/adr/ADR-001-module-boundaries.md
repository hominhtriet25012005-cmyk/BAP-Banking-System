# ADR-001: Ranh giới 6 Module Release 1, Đồ thị Phụ thuộc & Kiểm chứng Kiến trúc

- **Trạng thái:** Approved (2026-12-31)
- **Ngày:** 2026-12-31
- **Phạm vi:** Release 1 – Core Banking MVP

---

## 1. Bối cảnh (Context)

BAP Bank áp dụng kiến trúc **Modular Monolith + Spring Modulith + DDD + Clean Architecture** theo cấu trúc **Package by Feature**. Nếu không quy định rõ trách nhiệm sở hữu dữ liệu (*Data Ownership*) và chiều phụ thuộc ngay từ đầu, hệ thống rất dễ phát sinh phụ thuộc vòng (*Circular Dependency*), rò rỉ JPA Entity xuyên module, hoặc biến Shared Kernel thành "thùng rác dùng chung".

---

## 2. Quyết định Kiến trúc (Decision)

### 2.1. Danh sách 6 Module Release 1
Dưới root package `com.bap.bank`, hệ thống tổ chức đúng **6 module nghiệp vụ** (không tạo trước 6 module của Release 2/3):

| Module (Package) | Trách nhiệm nghiệp vụ (*Business Capability*) | Dữ liệu sở hữu (*Data Ownership*) |
|---|---|---|
| `identity` | Đăng ký thông tin xác thực, đăng nhập, phát hành/xác thực JWT, quản lý Role (`CUSTOMER`, `ADMIN`). | `user_account` |
| `customer` | Quản lý hồ sơ khách hàng mô phỏng và liên kết 1-1 với tài khoản đăng nhập (`user_id`). | `customer_profile` |
| `account` | Mở tài khoản thanh toán, sinh số tài khoản, quản lý vòng đời (`ACTIVE`/`FROZEN`), kiểm tra quyền sở hữu tài khoản, khóa bi quan bản ghi tài khoản. | `bank_account` |
| `transaction` | Điều phối giao dịch lõi (`DEPOSIT`, `TRANSFER`, `REVERSAL`), kiểm tra hạn mức R1 (`1.000 – 50.000.000 VND`), chống trùng (`Idempotency`), retry deadlock. | `banking_transaction`, `idempotency_record` |
| `ledger` | Sổ cái kép bất biến (`journal`, `posting`), danh mục tài khoản sổ cái (`ledger_account`), `balance_projection` và đối soát số dư. | `ledger_account`, `journal`, `posting`, `balance_projection` |
| `audit` | Ghi và tra cứu nhật ký kiểm toán cho giao dịch tài chính, sự kiện bảo mật và thao tác quản trị. | `audit_log` |

*(Ghi chú: Chỉ tạo package `shared` tối giản khi thật sự có kiểu dùng chung ổn định như chuẩn mã lỗi/tiền tệ; **tuyệt đối không** đánh dấu `shared` là `@ApplicationModule(type = OPEN)` để lách lỗi kiểm chứng).*

### 2.2. Đồ thị Phụ thuộc 1 chiều (Zero Circular Dependency)

```mermaid
flowchart TD
    TX["transaction (Payment Execution)"]
    ACC["account (Current Account)"]
    CUS["customer (Party Reference Data)"]
    IDN["identity (Identity & Access)"]
    LDG["ledger (Financial Accounting)"]
    AUD["audit (Audit Trail)"]

    TX --> ACC
    TX --> LDG
    TX --> AUD

    ACC --> CUS
    ACC --> LDG
    ACC --> AUD

    CUS --> IDN
    IDN --> AUD
```

**Giải thích từng cạnh phụ thuộc:**
- `transaction → account, ledger, audit`: Nhạc trưởng điều phối nạp/chuyển/hoàn tác trong cùng một Local DB Transaction.
- `account → customer`: Kiểm tra `customer_id` hợp lệ khi mở tài khoản và xác thực chủ sở hữu.
- `account → ledger`: Khởi tạo cặp `ledger_account` + `balance_projection = 0` nguyên tử ngay khi mở tài khoản mới, và đọc số dư hiện tại cho API tra cứu tài khoản.
- `account → audit`: Ghi nhận Audit Log đồng bộ khi Admin khóa/mở khóa tài khoản.
- `customer → identity`: `Customer` sở hữu endpoint `POST /api/v1/auth/register` và điều phối 1 transaction gọi `IdentityFacade` để tạo `user_account` + `customer_profile` (giữ đúng chiều 1 chiều `customer → identity`; `Identity` sở hữu `/api/v1/auth/login` và `/api/v1/auth/me` và không bao giờ gọi ngược `customer`).
- `identity → audit`: Ghi nhận Audit bảo mật khi đăng nhập thất bại hoặc bị chặn truy cập trái phép (`403`).
- `ledger` và `audit`: Là **2 module lá (leaf modules)** — bậc ra bằng 0, không phụ thuộc ngược bất kỳ module nghiệp vụ nào.

### 2.3. Quy tắc Đóng gói & Giao tiếp trong từng Module

Mỗi module tuân thủ cấu trúc chuẩn Clean Architecture + Spring Modulith:

```text
com.bap.bank.<module>/
├── package-info.java          # Khai báo @ApplicationModule(allowedDependencies = {...})
├── <Module>Facade.java        # Public API / Facade (hợp đồng nghiệp vụ mang invariant)
├── <PublicDto>.java           # Record/DTO bất biến cho giao tiếp liên module
└── internal/                  # ĐÓNG HOÀN TOÀN với module khác
    ├── web/                   # REST Controller, Request/Response DTO
    ├── application/           # Use Case / Application Service, Transaction boundary
    ├── domain/                # Aggregate/Entity logic, Domain Exception, Policy
    └── infrastructure/        # Spring Data JPA Repository, Mapper, Security/DB adapter
```

**Các quy tắc bắt buộc:**
1. Public Facade chỉ diễn đạt **thao tác nghiệp vụ có invariant** (ví dụ `lockActiveAccountForUpdate(...)`, `postTransferJournal(...)`), **không** trả về JPA Entity, `Repository`, hay cung cấp setter tùy tiện như `setBalance(...)`.
2. **Không có Foreign Key xuyên module** trong MySQL (chỉ dùng FK nội bộ trong cùng module). Tham chiếu liên module phải được kiểm tra qua Public Facade trong cùng transaction.
3. Controller tuyệt đối không trả trực tiếp JPA Entity và không gọi trực tiếp Repository.

---

## 3. Lợi ích, Hạn chế & Đánh đổi

- **Lợi ích:** Ngăn phụ thuộc vòng và trượt kiến trúc (*architecture drift*); tách biệt rõ dữ liệu tài chính (`ledger`) khỏi vận hành tài khoản (`account`); giữ chi phí vận hành đơn giản của 1 tiến trình Spring Boot nhưng sẵn sàng mở rộng lên 12 module ở R2/R3.
- **Hạn chế / Đánh đổi:**
  - Tăng nhẹ số lượng lớp DTO/Record tại biên module.
  - Bỏ FK xuyên module nghĩa là MySQL không tự chặn bản ghi mồ côi nếu có script SQL chạy tay ngoài ứng dụng → bù lại bằng kiểm tra qua Facade trong cùng TX và Integration Test.

---

## 4. Cách Kiểm chứng (Verification)

1. **Spring Modulith Test:** `ApplicationModules.of(BapBankingApplication.class).verify()` chạy bắt buộc trong Maven `verify` và CI để đảm bảo không có phụ thuộc vòng và không truy cập vào `..internal..` của module khác.
2. **ArchUnit Test Suite:**
   - Chặn mọi lớp ngoài module `X` truy cập vào `..X.internal..` hoặc `*Repository` của module `X`.
   - Chặn lớp `@RestController` phụ thuộc trực tiếp vào `*Repository` hoặc trả về lớp `@Entity`.
   - Chặn sử dụng `float` / `double` cho các trường/tham số liên quan tới tiền tệ.
3. **Migration Review:** Kiểm tra các file Flyway SQL không chứa `FOREIGN KEY` tham chiếu sang bảng thuộc module khác.
