# BAP Digital Banking System (BAP Bank)

> **Tuyên bố mô phỏng:** BAP Bank là hệ thống ngân hàng số **mô phỏng hoàn toàn** phục vụ mục đích nghiên cứu kiến trúc phần mềm, học tập và xây dựng Portfolio. Hệ thống **không sử dụng tiền thật**, không kết nối tài khoản ngân hàng thật và không lưu trữ thông tin định danh thật.

---

## 1. Tổng quan đề tài

- **Tên đề tài:** Thiết kế và xây dựng hệ thống website ngân hàng số mô phỏng áp dụng mô hình tổ chức kiến trúc **BAP (Banking Architecture Pattern)** bằng công nghệ **Java Spring Boot** và **ReactJS**.
- **Chủ dự án (Project Owner):** Hồ Minh Triết.
- **Trạng thái hiện tại:** Hoàn tất **Release 1 – Core Banking MVP** (6 module Backend + 2 Portal Frontend + 36/36 automated tests trên MySQL Test DB độc lập + Postman Collection + Bộ giáo trình tự học 7 Task).
- **Phương pháp phát triển:** Incremental Vertical Slice + AI-Assisted Software Development (Antigravity/Gemini làm Orchestrator + OpenAI Codex làm Technical Agent qua MCP, dưới cơ chế kiểm soát **Approval Gate**).

---

## 2. Kiến trúc BAP (Banking Architecture Pattern)

BAP tổ chức ứng dụng **Modular Monolith** theo **Business Capability** và **Bounded Context** (tham khảo **Vietcombank**, **Monzo Bank** và **BIAN Service Landscape**), không ánh xạ cứng 1 phòng ban = 1 module:

```mermaid
flowchart LR
    FE["ReactJS + TypeScript\n(Customer Portal & Backoffice Portal)"]
    subgraph BE["Spring Boot 3.5 + Spring Modulith (Modular Monolith)"]
        IDN["identity\n(JWT & RBAC)"]
        CUS["customer\n(Hồ sơ KH)"]
        ACC["account\n(TK VND & Trạng thái)"]
        TX["transaction\n(Chuyển/Nạp/Hoàn tác\n& Idempotency)"]
        LDG["ledger\n(Sổ cái kép &\nBalance Projection)"]
        AUD["audit\n(Nhật ký Kiểm toán)"]
    end
    DB[("MySQL 9.2 InnoDB\nbap_dev / bap_test\nFlyway V1..V4")]

    FE --> BE
    TX --> ACC
    TX --> LDG
    TX --> AUD
    ACC --> CUS
    ACC --> LDG
    ACC --> AUD
    CUS --> IDN
    IDN --> AUD
    BE --> DB
```

### Điểm nhấn kỹ thuật cốt lõi (Release 1)
- **Kiểm chứng ranh giới tự động:** **Spring Modulith** + **ArchUnit** (không phụ thuộc vòng, cấm truy cập chéo `internal`/Repository, cấm `float`/`double` cho tiền tệ, không FK xuyên module).
- **Sổ cái kép bất biến (`Double-entry Ledger`):** Mọi giao dịch đều ghi `journal` + các dòng `posting` có **Tổng `DEBIT` = Tổng `CREDIT`**, bảo vệ 3 lớp (**Application Single Writer** + **DB Grants `SELECT`/`INSERT` only** + **`BEFORE UPDATE`/`DELETE` Triggers**).
- **Xử lý đồng thời & Chống trừ trùng:** Khóa bi quan **`SELECT ... FOR UPDATE`** theo thứ tự **`Account → Ledger`** với **`account_id` tăng dần** chống Deadlock; `Idempotency-Key` lưu `UNIQUE(principal_id, operation, idempotency_key)` hạn 24h; Retry Deadlock đặt ngoài `@Transactional`.
- **An ninh & Truy vết:** BCrypt + HS256 JWT (30 phút), phân quyền `CUSTOMER`/`ADMIN`, chống IDOR (`404` cho chi tiết tài khoản/giao dịch người khác, `403` + Audit `ACCESS_DENIED_403` cho sai quyền/chuyển tiền trái phép), Audit đồng bộ trong TX tiền (`Propagation.MANDATORY`) và Audit bảo mật độc lập (`REQUIRES_NEW`).
- **Tiền tệ & Thời gian chuẩn hóa:** VND dùng `BigDecimal` / `DECIMAL(19,0)` / API **Decimal String** (`AmountStringDeserializer` chặn JSON number); thời gian lưu **UTC** (`DATETIME(6)`), hiển thị **`Asia/Ho_Chi_Minh`**.

---

## 3. Công nghệ sử dụng

| Tầng | Phiên bản & Công nghệ đã khóa |
|---|---|
| **Backend** | Java **21 LTS**, Spring Boot **3.5.16**, Maven Wrapper (`mvnw`), Spring Security + Nimbus JWT, Spring Data JPA/Hibernate (`validate`), Spring Modulith **1.4.14**, Jakarta Bean Validation, Springdoc OpenAPI **2.8.15** |
| **Frontend** | React **19**, TypeScript **5.8**, Vite **6**, Material UI **7**, React Router **7**, TanStack Query **5**, Axios |
| **Database** | MySQL **9.2.0** InnoDB (chạy cục bộ, không cần container), Flyway **11.7.2** (`V1..V4`), tách 2 DB (`bap_dev` & `bap_test`) và 2 user (`bap_migrator` & `bap_app`) |
| **Testing & CI** | JUnit 5, Mockito, Spring Boot Test, ArchUnit **1.4.2**, Spring Modulith Verification, Postman Collection v2.1, GitHub Actions (`mysql:9.2.0` service container) |

---

## 4. Hướng dẫn Cài đặt & Khởi chạy cục bộ (Windows)

### Bước 1: Yêu cầu môi trường
- **JDK 21** (ví dụ JetBrains Runtime 21 hoặc Temurin 21).
- **MySQL Server 9.2** (chạy tại `localhost:3306`) và **MySQL Workbench**.
- **Node.js 20+** & **npm 10+**.

### Bước 2: Khởi tạo Database & Quyền tối thiểu (Chạy 1 lần)
1. Mở [scripts/mysql-init-local.sql](./scripts/mysql-init-local.sql) trong **MySQL Workbench** bằng tài khoản `root` và chạy để tạo `bap_dev`, `bap_test`, cùng 2 tài khoản cục bộ `bap_migrator` và `bap_app`.
2. Tạo file cấu hình cục bộ (đã nằm trong `.gitignore`, không commit lên Git) tại `backend/src/main/resources/application-local.yml` theo mẫu trong [backend/src/main/resources/application-local.yml.example](./backend/src/main/resources/application-local.yml.example).
3. Chạy Flyway migration (`V1..V4`) cho `bap_dev` bằng quyền `bap_migrator` (hoặc chạy qua Maven `flyway:migrate`), sau đó cấp quyền runtime tối thiểu cho `bap_app` theo phần cuối của `scripts/mysql-init-local.sql`.

### Bước 3: Khởi chạy Backend (Cổng `8080`)
Mở PowerShell tại `D:\BAP\backend` (hoặc nhấn Run `BapBankingApplication` trong IntelliJ IDEA với profile `local` và JDK 21):

```powershell
$env:JAVA_HOME = 'C:\Users\APC\.jdks\jbr-21.0.11'
$env:Path = "$env:JAVA_HOME\bin;$env:Path"
cd D:\BAP\backend
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local"
```

- Swagger UI / OpenAPI: `http://localhost:8080/swagger-ui/index.html`
- OpenAPI JSON: `http://localhost:8080/v3/api-docs`

### Bước 4: Khởi chạy Frontend (Cổng `5173`)
Mở terminal tại `D:\BAP\frontend`:

```powershell
cd D:\BAP\frontend
npm install
npm run dev
```

- Trang chọn cổng: `http://localhost:5173`
- Cổng Khách Hàng (*Customer Portal*): `http://localhost:5173/customer`
- Cổng Quản Trị (*Backoffice Portal*): `http://localhost:5173/admin`
- Tài khoản `ADMIN` mặc định (chỉ dùng cho môi trường cục bộ): `admin@bapbank.local` / `Admin@Local2026`

---

## 5. Hướng dẫn Chạy Bộ Kiểm thử Tự động (36/36 Tests)

> **Quy tắc tuyệt đối:** Bộ Integration Test chỉ được chạy trên MySQL Test DB độc lập (`bap_test`). `TestDatabaseSafetyGuard` sẽ chặn khởi động nếu cấu hình trỏ nhầm vào `bap_dev`.

### Kiểm thử Backend (Unit + Spring Modulith + ArchUnit + MySQL Integration Tests)
```powershell
$env:JAVA_HOME = 'C:\Users\APC\.jdks\jbr-21.0.11'
$env:Path = "$env:JAVA_HOME\bin;$env:Path"
$env:BAP_TEST_DB_APP_USER = 'bap_app'
$env:BAP_TEST_DB_APP_PASSWORD = 'BapApp@Local2026'
$env:BAP_TEST_DB_MIGRATOR_USER = 'bap_migrator'
$env:BAP_TEST_DB_MIGRATOR_PASSWORD = 'BapMigrator@Local2026'
cd D:\BAP\backend
.\mvnw.cmd -B verify
```

### Kiểm thử TypeScript & Build Frontend
```powershell
cd D:\BAP\frontend
npm run typecheck
npm run build
```

### Kiểm thử API bằng Postman
Import file [postman/BAP-Bank-Release1.postman_collection.json](./postman/BAP-Bank-Release1.postman_collection.json) vào Postman và chạy lần lượt các thư mục `0 → 4` (collection đã có script tự lưu JWT token, Account ID và tự sinh `Idempotency-Key`).

---

## 6. Kịch bản Demo 5 Phút (End-to-End 2 Portals)

1. **Tạo 2 Khách hàng & mở tài khoản VND:**
   - Vào `http://localhost:5173/customer/register` đăng ký **Khách A** (`an@test.local`), đăng nhập → bấm **"Mở tài khoản VND mới"** (ghi nhớ số tài khoản `BAP...` của A).
   - Đăng xuất, đăng ký **Khách B** (`binh@test.local`), đăng nhập → bấm **"Mở tài khoản VND mới"** (ghi nhớ số tài khoản `BAP...` của B).
2. **Admin nạp tiền mô phỏng qua Sổ cái kép:**
   - Vào `http://localhost:5173/admin/login` đăng nhập `admin@bapbank.local` / `Admin@Local2026`.
   - Tại tab **Quản lý Tài khoản & Nạp tiền**, bấm **"Nạp tiền"** `500000` VND cho tài khoản của **Khách A**.
3. **Khách A chuyển tiền nội bộ sang Khách B:**
   - Quay lại Cổng Khách Hàng đăng nhập **Khách A** → mở tab **Chuyển tiền nội bộ** → chuyển `120000` VND sang số tài khoản của **Khách B**.
   - Xem số dư A giảm còn `380.000 VND`; mở tab **Lịch sử giao dịch** thấy dòng `TRANSFER` (**Tiền ra `-120.000 VND`**) và `DEPOSIT` (**Tiền vào `+500.000 VND`**).
4. **Admin kiểm toán toàn vẹn trên Backoffice:**
   - Đăng nhập lại Cổng Quản Trị:
     - Tab **Lịch sử Giao dịch**: thấy cả lệnh `DEPOSIT` và `TRANSFER`.
     - Tab **Sổ cái kép (Ledger)**: thấy thẻ **Đối soát Sổ cái cân bằng 100%** (`SIMULATED_CASH = 500.000 VND` = tổng số dư `A 380.000 + B 120.000`), bấm **"Xem Postings"** để xem từng cặp `DEBIT` / `CREDIT` cân bằng.
     - Tab **Nhật ký Kiểm toán (Audit)**: thấy dấu vết `DEPOSIT_COMPLETED`, `TRANSFER_COMPLETED` và thử đăng nhập sai mật khẩu để thấy `LOGIN_FAILED`.

---

## 7. Checklist Nghiệm thu Release 1 (Definition of Done)

- [x] Đăng ký & đăng nhập bằng BCrypt + HS256 JWT hoạt động chính xác.
- [x] Phân quyền RBAC (`CUSTOMER` / `ADMIN`) & chống IDOR (`404` chi tiết, `403` + `ACCESS_DENIED_403` khi sai quyền).
- [x] Mở tài khoản VND & tra cứu số dư từ `balance_projection`.
- [x] Nạp tiền mô phỏng chỉ dành cho `ADMIN`, ghi qua Sổ cái kép (`DEBIT SIMULATED_CASH` / `CREDIT CUSTOMER`).
- [x] Chuyển tiền nội bộ VND có kiểm tra chủ sở hữu, số dư, trạng thái `ACTIVE`/`FROZEN`, hạn mức `1.000 – 50.000.000 VND`.
- [x] Chống trùng giao dịch (`Idempotency-Key` 24h, replay `201` khi trùng payload, `409` khi xung đột/hết hạn).
- [x] Chống Deadlock & Race Condition (khóa bi quan `Account → Ledger` theo `account_id` tăng dần — kiểm chứng bằng test 10 luồng tranh chấp & 6 luồng chuyển chéo `A ↔ B`).
- [x] Hoàn tác (`Reversal`) ở tầng Backend + Integration Test (`DEPOSIT` & `TRANSFER`, chỉ 1 lần, từ chối khi thiếu số dư hoặc `FROZEN`).
- [x] Rollback nhất quán khi lỗi nghiệp vụ hoặc lỗi ghi Audit (`Slice3AuditRollbackIT`).
- [x] Sổ cái kép cân bằng & bảo vệ bất biến 3 lớp (`Application Single Writer` + DB grants + Triggers).
- [x] Architecture Tests (`Spring Modulith` + `ArchUnit`) + Unit Tests + MySQL Integration Tests (**36/36 PASS**).
- [x] Customer Portal (4 tabs) & Backoffice Portal (5 tabs) build sạch (`npm run typecheck && npm run build`).
- [x] Postman Collection v2.1, README hướng dẫn Demo & Bộ giáo trình tự học 7 Task.

---

## 8. Tài liệu kiến trúc & Giáo trình Tự học

- [AGENTS.md](./AGENTS.md): Quy tắc phối hợp AI Agents & Approval Gate.
- [docs/00-project-vision.md](./docs/00-project-vision.md) · [docs/01-project-status.md](./docs/01-project-status.md) · [docs/02-bap-principles.md](./docs/02-bap-principles.md)
- [docs/03-database-erd.md](./docs/03-database-erd.md) · [docs/04-api-contract.md](./docs/04-api-contract.md)
- **ADRs:** [ADR-001](./docs/adr/ADR-001-module-boundaries.md) · [ADR-002](./docs/adr/ADR-002-double-entry-ledger.md) · [ADR-003](./docs/adr/ADR-003-transaction-locking-idempotency.md) · [ADR-004](./docs/adr/ADR-004-security-rbac-audit.md)
- **Giáo trình Tự học Nghiệp vụ & Code (7 Task + Sơ đồ Mermaid):** [docs/study/00-study-roadmap.md](./docs/study/00-study-roadmap.md)
