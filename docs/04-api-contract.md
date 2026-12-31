# 04 – Hợp đồng API (API Contract v1) & Bảng Tương thích Công nghệ

- **Trạng thái:** Approved (2026-12-31)
- **Ngày:** 2026-12-31
- **Phạm vi:** Release 1 – Core Banking MVP (Customer Portal + Backoffice Portal)

---

## 1. Quy ước Chung cho REST API v1

- **Base URL:** `/api/v1`
- **Định dạng:** `application/json; charset=UTF-8`, đặt tên trường `camelCase`.
- **Xác thực:** Header `Authorization: Bearer <accessToken>` cho mọi endpoint yêu cầu đăng nhập.
- **Tiền tệ VND:**
  - Mọi trường `amount`, `balance`, `balanceAfter` truyền dạng **Decimal String** nguyên dương (ví dụ `"50000"`, regex `^[1-9][0-9]*$` cho request số tiền giao dịch; `"0"` hợp lệ cho số dư).
  - Tuyệt đối không dùng JSON number cho tiền tệ để tránh mất độ chính xác ở JavaScript/IEEE-754.
  - Hạn mức tĩnh R1 (Backend config): tối thiểu `"1000"` VND, tối đa `"50000000"` VND mỗi lần nạp hoặc chuyển.
- **Thời gian:** Chuẩn ISO-8601 UTC (`Instant`, ví dụ `"2026-12-31T07:30:00.123456Z"`). Frontend chịu trách nhiệm format hiển thị theo múi giờ **`Asia/Ho_Chi_Minh`**.
- **Idempotency:** Mọi endpoint ghi tiền (`DEPOSIT`, `TRANSFER`) **bắt buộc** truyền header `Idempotency-Key: <UUIDv4>` (`1..128` ký tự, phân biệt hoa thường). Frontend phải tạo UUIDv4 mới cho mỗi lần người dùng nhấn xác nhận giao dịch mới.
- **Phân trang:** Query chuẩn `?page=0&size=20&sort=createdAt,desc`, phản hồi bọc trong `PageResponse<T>` (`items`, `page`, `size`, `totalElements`, `totalPages`).

---

## 2. Chuẩn Phản hồi Lỗi (RFC 9457 Problem Details)

Mọi lỗi `4xx` / `5xx` trả về `Content-Type: application/problem+json` (không lộ stack trace, tên bảng DB hay thông tin nhạy cảm):

```json
{
  "type": "https://bap-bank.local/problems/insufficient-funds",
  "title": "Insufficient Funds",
  "status": 422,
  "detail": "Account balance is insufficient to complete this transfer.",
  "instance": "/api/v1/transactions/transfers",
  "errorCode": "INSUFFICIENT_FUNDS",
  "timestamp": "2026-12-31T07:30:00.123456Z"
}
```

### Bảng Mã lỗi Nghiệp vụ Chuẩn (`errorCode`)

| HTTP Status | `errorCode` | Ý nghĩa |
|---:|---|---|
| `400` | `VALIDATION_ERROR` | Dữ liệu đầu vào sai định dạng (thiếu field, `amount` chứa thập phân `"100.5"`, `"00100"`, thiếu `Idempotency-Key`). |
| `401` | `INVALID_CREDENTIALS` | Sai email hoặc mật khẩu (không tiết lộ email có tồn tại hay không). |
| `401` | `UNAUTHORIZED` | Thiếu JWT hoặc JWT hết hạn/không hợp lệ. |
| `403` | `ACCESS_DENIED` | Sai vai trò (Customer gọi API Admin) hoặc vi phạm sở hữu tài nguyên (IDOR). |
| `404` | `RESOURCE_NOT_FOUND` | Không tìm thấy tài khoản/giao dịch/khách hàng. |
| `409` | `EMAIL_ALREADY_EXISTS` | Email đã được đăng ký. |
| `409` | `IDEMPOTENCY_KEY_CONFLICT` | Trùng `Idempotency-Key` nhưng nội dung payload khác giao dịch gốc. |
| `409` | `IDEMPOTENCY_KEY_EXPIRED` | `Idempotency-Key` đã quá hạn lưu 24 giờ, cần sinh key mới. |
| `422` | `INSUFFICIENT_FUNDS` | Số dư không đủ để chuyển tiền hoặc hoàn tác. |
| `422` | `ACCOUNT_FROZEN` | Tài khoản nguồn hoặc đích đang bị khóa (`FROZEN`). |
| `422` | `LIMIT_EXCEEDED` | Số tiền nằm ngoài hạn mức R1 (`1.000 – 50.000.000 VND`). |
| `422` | `SAME_ACCOUNT_TRANSFER` | Không được chuyển tiền sang chính tài khoản nguồn. |
| `503` | `TRANSACTION_STATUS_UNKNOWN` | Hết thời gian chờ khi chưa xác định được trạng thái commit; client nên thử lại an toàn với **cùng `Idempotency-Key`**. |

---

## 3. Danh mục Endpoints Release 1

### 3.1. Nhóm Auth (`Identity & Access` + `Customer`)

| Method | Path | Role | Mô tả & Payload chính |
|---|---|---|---|
| `POST` | `/api/v1/auth/register` | `PUBLIC` | Khách hàng tự đăng ký. Request: `{ email, password, fullName, phoneNumber? }`. Response `201`: `{ userId, customerId, email, fullName, role }`. |
| `POST` | `/api/v1/auth/login` | `PUBLIC` | Đăng nhập (Customer & Admin). Request: `{ email, password }`. Response `200`: `{ accessToken, tokenType: "Bearer", expiresInSeconds, user: { userId, email, role } }`. |
| `GET` | `/api/v1/auth/me` | `CUSTOMER`, `ADMIN` | Lấy thông tin người dùng hiện tại từ JWT. |

### 3.2. Nhóm Customer (`Customer`)

| Method | Path | Role | Mô tả & Payload chính |
|---|---|---|---|
| `GET` | `/api/v1/customers/me` | `CUSTOMER` | Xem hồ sơ khách hàng của chính mình. |
| `PATCH` | `/api/v1/customers/me` | `CUSTOMER` | Cập nhật hồ sơ (`fullName`, `phoneNumber` mô phỏng). |
| `GET` | `/api/v1/admin/customers` | `ADMIN` | Danh sách khách hàng (phân trang, tìm theo email/tên). |

### 3.3. Nhóm Account (`Account` + đọc số dư qua `Ledger`)

| Method | Path | Role | Mô tả & Payload chính |
|---|---|---|---|
| `POST` | `/api/v1/accounts` | `CUSTOMER` | Mở tài khoản VND mới (tự động tạo `ledger_account` + `balance_projection = "0"`). Response `201`: `{ accountId, accountNumber, currency: "VND", status: "ACTIVE", balance: "0", createdAt }`. |
| `GET` | `/api/v1/accounts` | `CUSTOMER` | Danh sách tài khoản & số dư của chính khách hàng. |
| `GET` | `/api/v1/accounts/{accountId}` | `CUSTOMER` | Xem chi tiết 1 tài khoản của chính mình (kiểm tra ownership ngay trong query; tài khoản ngoài phạm vi trả **`404 Not Found`** để chống lộ ID). |
| `GET` | `/api/v1/admin/accounts` | `ADMIN` | Xem toàn bộ tài khoản khách hàng (phân trang, lọc theo `status`, `accountNumber`). |
| `PATCH` | `/api/v1/admin/accounts/{accountId}/status` | `ADMIN` | Khóa hoặc mở khóa tài khoản. Request: `{ status: "FROZEN" | "ACTIVE", reason }`. Ghi Audit đồng bộ. |

### 3.4. Nhóm Transaction (`Transaction` + `Account` + `Ledger` + `Audit`)

| Method | Path | Role | Header bắt buộc | Mô tả & Payload chính |
|---|---|---|---|---|
| `POST` | `/api/v1/admin/transactions/deposits` | `ADMIN` | `Idempotency-Key` | Nạp tiền mô phỏng qua `SIMULATED_CASH`. Request: `{ targetAccountId, amount, description }`. Response `201`: `{ transactionId, referenceCode, type: "DEPOSIT", targetAccountId, amount, currency: "VND", targetBalanceAfter, createdAt }`. |
| `POST` | `/api/v1/transactions/transfers` | `CUSTOMER` | `Idempotency-Key` | Chuyển tiền nội bộ VND. Request: `{ sourceAccountId, targetAccountNumber, amount, description }`. Response `201`: `{ transactionId, referenceCode, type: "TRANSFER", sourceAccountId, targetAccountId, targetAccountNumber, amount, currency: "VND", sourceBalanceAfter, createdAt }`. |
| `GET` | `/api/v1/transactions` | `CUSTOMER`, `ADMIN` | — | Lịch sử giao dịch phân trang (`accountId`, `type`, `from`, `to`). Với `CUSTOMER`: `Transaction` lấy tập `accountId` của caller qua `AccountFacade` và bắt buộc lọc `(source_account_id IN (...) OR target_account_id IN (...))` cho cả truy vấn dữ liệu lẫn count (kể cả khi không truyền `accountId`). `ADMIN` được xem toàn bộ danh sách giao dịch trong Backoffice Portal. |
| `GET` | `/api/v1/transactions/{transactionId}` | `CUSTOMER`, `ADMIN` | — | Chi tiết 1 giao dịch; với `CUSTOMER`, ràng buộc ownership ngay trong query (giao dịch ngoài phạm vi trả **`404 Not Found`** để chống lộ ID). |

> **Ghi chú về Reversal trong R1:** Theo quyết định Project Owner, `REVERSAL` được triển khai đầy đủ ở tầng **Backend Domain/Service + Integration Test** trong R1 (không mở màn hình UI ở Backoffice Portal R1; endpoint quản trị & UI Reversal sẽ hoàn thiện cùng Maker–Checker ở Release 2).

### 3.5. Nhóm Admin Ledger & Audit Viewer (`Ledger`, `Audit` — Read-Only)

| Method | Path | Role | Mô tả |
|---|---|---|---|
| `GET` | `/api/v1/admin/ledger/journals` | `ADMIN` | Xem danh sách chứng từ sổ cái (`journal`) kèm phân trang, lọc theo loại (`DEPOSIT`/`TRANSFER`/`REVERSAL`) và khoảng thời gian UTC. |
| `GET` | `/api/v1/admin/ledger/journals/{journalId}` | `ADMIN` | Xem chi tiết 1 `journal` cùng toàn bộ các dòng `posting` (`DEBIT`/`CREDIT`, `amount`). |
| `GET` | `/api/v1/admin/audit-logs` | `ADMIN` | Tra cứu `audit_log` phân trang, lọc theo `action`, `outcome`, `actorUserId`, khoảng thời gian. |

---

## 4. Pipeline OpenAPI → TypeScript Codegen

1. Backend bật **Springdoc OpenAPI** sinh spec tại `/v3/api-docs` (JSON) và Swagger UI tại `/swagger-ui.html` (chỉ bật ở profile `dev`/`local`).
2. Trong Frontend (`frontend/`), dùng `openapi-typescript` sinh file kiểu tĩnh tự động vào `src/api/generated/schema.d.ts` (kèm script `npm run api:generate`).
3. **Quy tắc bắt buộc:**
   - Tuyệt đối không sửa tay file trong `src/api/generated/`.
   - Kiểm tra trường `amount` và `balance` sau codegen luôn có kiểu `string` (không bao giờ thành `number`).
   - Kiểm tra Breaking Changes trước khi merge bất kỳ thay đổi DTO nào.

---

## 5. Bảng Tương thích Công nghệ (Compatibility Matrix – Dự kiến cho Slice 0)

*(Phiên bản patch cụ thể sẽ được xác minh trực tiếp với Maven Central và npm registry khi khởi tạo Slice 0 ở Chặng 3; tuyệt đối không dùng phiên bản chưa chạy thử).*

### 5.1. Môi trường Máy cục bộ & CI
| Thành phần | Phiên bản mục tiêu | Trạng thái trên máy cục bộ (đã kiểm chứng) | GitHub Actions CI |
|---|---|---|---|
| **JDK** | **Java 21 LTS** (Eclipse Temurin 21) | Hiện PATH là `jdk-23`; có sẵn `jbr-21.0.11` → sẽ cài/cấu hình **Temurin JDK 21** ở Slice 0 | `actions/setup-java@v4` (`temurin`, `21`) |
| **Build Tool** | **Maven Wrapper (`3.9.x`)** | `mvn` chưa có trên PATH → dùng `mvnw.cmd` | `./mvnw verify` |
| **Database** | **MySQL Community Server `9.2.0`** | **Đã cài và đang chạy cổng `3306`** (`mysqld Ver 9.2.0`) | Service container `mysql:9.2.0` (pinned) |
| **Node.js / npm** | **Node `24.16.0` / npm `11.13.0`** | **Đã cài sẵn trên PATH** | `actions/setup-node@v4` (`24`) |

### 5.2. Backend Dependencies (Java 21 + MySQL 9.2)
| Thư viện | Nhánh phiên bản tương thích | Ghi chú kỹ thuật quan trọng |
|---|---|---|
| **Spring Boot** | `3.5.x` (latest stable patch, ví dụ `3.5.16`) | Ổn định với Spring Modulith `1.4.x` và Springdoc `2.x`. *(Lưu ý bảo trì: nhánh OSS 3.5 đã qua mốc hỗ trợ chính thức giữa 2026 — ghi nhận như đánh đổi có ý thức cho dự án học tập/portfolio để giữ độ ổn định với hệ sinh thái Springdoc 2.x/Modulith 1.4.x).* |
| **Spring Modulith** | `1.4.x` (BOM khớp Boot 3.5) | Dùng `spring-modulith-starter-core` và `spring-modulith-starter-test`. |
| **MySQL Connector/J** | Boot BOM managed (`9.x`, ví dụ `9.7.0`) | Dùng bản do Spring Boot BOM quản lý (không cần tự ép hạ xuống `9.2.0`); bắt buộc cấu hình UTC + test round-trip thực tế. |
| **Flyway** | Boot BOM managed (`11.x`, gồm `flyway-core` + `flyway-mysql`) | **Cảnh báo tương thích cần kiểm chứng ở Slice 0:** Redgate không liệt kê chính thức MySQL `9.2` (bản Innovation đã qua vòng hỗ trợ) trong danh sách verified của Flyway. Bắt buộc chạy thực nghiệm `migrate → Hibernate validate → integration tests` trên `bap_test` với MySQL `9.2.0` (và xác minh image CI `mysql:9.2.0`), hoặc chuyển sang **MySQL 8.4 LTS** nếu phát sinh lỗi tương thích. |
| **Spring Security + JWT** | `spring-boot-starter-oauth2-resource-server` (Nimbus JOSE) | Khuyến nghị dùng starter chính chủ của Spring Boot thay vì `jjwt`: `JwtDecoder` (HS256, xác thực `iss`, `aud`, `exp`, map `roles` giữ đúng 1 tiền tố `ROLE_`) + `JwtEncoder` phát token tại `/api/v1/auth/login`. |
| **Springdoc OpenAPI** | `2.8.x` – `2.10.x` | Dùng nhánh `2.x` khớp Spring Boot `3.5.x` (không kéo nhánh `3.x` của Boot 4). |
| **ArchUnit** | `1.4.x` (`archunit-junit5`) | Kiểm chứng quy tắc Clean Architecture/BAP bổ sung cho Spring Modulith. |
| **Lombok** | Boot managed (`1.18.x`) | Dùng có chừng mực (tránh `@Data` trên JPA Entity). |

### 5.3. Frontend Dependencies (React + TypeScript)
| Thư viện | Nhánh phiên bản dự kiến | Ghi chú |
|---|---|---|
| **Vite + React + TypeScript** | Vite `6.x` / `7.x`, React `18.3.x` hoặc `19.x`, TS `5.x` | Xác minh tương thích MUI + Node 24 khi khởi tạo `frontend/`. |
| **UI & State** | Material UI (`@mui/material`), React Router (`v6`/`v7`), TanStack Query (`v5`), Axios (`1.x`) | Dùng chung layout & auth guard cho Customer Portal và Backoffice Portal. |
| **OpenAPI Codegen** | `openapi-typescript` (`7.x`) | Sinh `schema.d.ts` gọn nhẹ, kiểm tra giữ `amount: string`. |
