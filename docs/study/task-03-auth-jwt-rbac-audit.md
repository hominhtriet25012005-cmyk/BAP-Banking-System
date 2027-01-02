# Task 3 – Quy trình An ninh Ngân hàng: Đăng ký, Đăng nhập JWT, RBAC & Audit (Slice 1)

> **Mục tiêu Task 3:** Hiểu trọn vẹn quy trình nghiệp vụ "Onboarding (đăng ký khách hàng) → Xác thực (Authentication) → Phân quyền (Authorization / RBAC / IDOR) → Camera Kiểm toán (Audit Log)" qua sơ đồ quy trình ngân hàng và code thật của Slice 1.

---

## 1. Quy trình 1: Khách hàng tự Đăng ký mở hồ sơ (Onboarding)

**Câu hỏi nghiệp vụ:** Tại sao ngân hàng tách bảng `user_account` (đăng nhập) với `customer_profile` (hồ sơ khách), nhưng khi đăng ký lại phải tạo **cùng lúc cả hai**?
- Tách bảng để `Identity` chỉ lo mật khẩu/quyền hạn, còn `Customer` lo thông tin con người (sau này thêm địa chỉ, định danh KYC, phân hạng VIP mà không đụng bảng bảo mật).
- Tạo cùng lúc trong **1 `@Transactional`** để không bao giờ có user đăng nhập được mà lại thiếu hồ sơ khách hàng!

```mermaid
flowchart TD
    START["Khách nhập Email, Mật khẩu, Họ tên (CustomerRegisterPage)"]
    VAL{"1. Kiểm tra định dạng đầu vào (@Valid)"}
    ERR400["Trả 400 VALIDATION_ERROR"]
    TX_START["2. CustomerService.register() mở @Transactional"]
    IDN_CALL["3. Gọi IdentityFacade.createCustomerUser()"]
    DUP{"Email (lowercase) đã tồn tại?"}
    ERR409["Rollback -> Trả 409 EMAIL_ALREADY_EXISTS"]
    HASH["4. Băm mật khẩu bằng BCrypt + Lưu user_account (ROLE_CUSTOMER)"]
    PROF["5. Lưu customer_profile (user_id, full_name, phone)"]
    COMMIT["6. COMMIT đồng thời cả 2 bảng -> Trả 201 Created"]

    START --> VAL
    VAL -- "Sai" --> ERR400
    VAL -- "Đúng" --> TX_START
    TX_START --> IDN_CALL
    IDN_CALL --> DUP
    DUP -- "Có" --> ERR409
    DUP -- "Chưa" --> HASH
    HASH --> PROF
    PROF --> COMMIT
```

- **File code thật để mở đọc (có chú thích tiếng Việt):**
  - [CustomerRegistrationController.java](../../backend/src/main/java/com/bap/bank/customer/internal/web/CustomerRegistrationController.java)
  - [CustomerService.java](../../backend/src/main/java/com/bap/bank/customer/internal/application/CustomerService.java) (hàm `register`)
  - [IdentityService.java](../../backend/src/main/java/com/bap/bank/identity/internal/application/IdentityService.java) (hàm `createCustomerUser`)

---

## 2. Quy trình 2: Đăng nhập lấy thẻ JWT & Ghi Camera khi nhập sai mật khẩu

```mermaid
flowchart TD
    REQ["Người dùng gửi Email + Mật khẩu tới POST /api/v1/auth/login"]
    FIND{"Tìm user_account theo email & status == ACTIVE?"}
    CHECK{"BCrypt.matches(mật khẩu nhập, password_hash)?"}
    AUDIT_FAIL["Gọi AuditFacade.recordSecurityEvent(LOGIN_FAILED) trong TX riêng (KHÔNG lưu mật khẩu gốc!)"]
    ERR401["Trả 401 INVALID_CREDENTIALS (Không lộ email có tồn tại hay không)"]
    MINT["JwtTokenService ký JWT HS256 (sub, email, roles, iss=bap-bank, aud=bap-api, hạn 30 phút)"]
    OK200["Trả 200 OK (Cache-Control: no-store) + accessToken"]

    REQ --> FIND
    FIND -- "Không tìm thấy / DISABLED" --> AUDIT_FAIL
    FIND -- "Có" --> CHECK
    CHECK -- "Sai mật khẩu" --> AUDIT_FAIL
    AUDIT_FAIL --> ERR401
    CHECK -- "Đúng" --> MINT
    MINT --> OK200
```

### Tính chất bảo mật đáng học trong code:
1. **Chống dò email (*User Enumeration*):** Dù email không tồn tại hay sai mật khẩu đều trả chung 1 câu `401 INVALID_CREDENTIALS` (và thậm chí `IdentityService` còn chạy băm giả/so sánh nhất quán để kẻ tấn công không đoán được email nào đã đăng ký).
2. **`Cache-Control: no-store`** ở [AuthController.java](../../backend/src/main/java/com/bap/bank/identity/internal/web/AuthController.java): Ra lệnh cho trình duyệt và proxy mạng không được lưu đệm response chứa JWT.
3. **Tài khoản `ADMIN` mặc định:** Được tạo an toàn qua [DefaultAdminBootstrap.java](../../backend/src/main/java/com/bap/bank/identity/internal/application/DefaultAdminBootstrap.java) đọc từ cấu hình local (`application-local.yml`, đã nằm trong `.gitignore`), không bao giờ viết cứng mật khẩu thật vào mã nguồn Git!

---

## 3. Quy trình 3: Kiểm soát Cổng Bảo vệ (`SecurityConfig`) mỗi khi có Request API

Mọi request gửi tới Backend đều phải đi qua **trạm gác `SecurityFilterChain`** trước khi chạm tới Controller:

```mermaid
flowchart TD
    IN["Request HTTP gửi tới Spring Boot"]
    PUB{"Đường dẫn công khai (/auth/login, /auth/register, /system/info)?"}
    JWT{"Có header Authorization: Bearer & chữ ký HS256, iss, aud, exp hợp lệ?"}
    ERR401["authenticationEntryPoint -> Trả 401 UNAUTHORIZED (RFC 9457)"]
    ROLE{"Đúng Role cho tuyến đường? (/admin/** cần ADMIN; /customers/** & /accounts/** cần CUSTOMER)"}
    AUDIT403["accessDeniedHandler -> Ghi Audit ACCESS_DENIED_403 (1 lần duy nhất!)"]
    ERR403["Trả 403 ACCESS_DENIED (RFC 9457)"]
    CTRL["Cho đi vào Controller xử lý nghiệp vụ"]

    IN --> PUB
    PUB -- "Đúng" --> CTRL
    PUB -- "Không" --> JWT
    JWT -- "Thiếu / Hết hạn / Giả mạo" --> ERR401
    JWT -- "Hợp lệ" --> ROLE
    ROLE -- "Sai vai trò" --> AUDIT403
    AUDIT403 --> ERR403
    ROLE -- "Đúng vai trò" --> CTRL
```

### Tại sao `AuditService` lại có 2 hàm khác nhau?
Mở [AuditService.java](../../backend/src/main/java/com/bap/bank/audit/internal/application/AuditService.java) bạn sẽ thấy rõ triết lý ngân hàng:
- **`recordInCurrentTransaction` (`Propagation.MANDATORY`):** Dùng khi **nạp tiền / chuyển tiền / khóa tài khoản**. Nếu lưu Audit lỗi → hủy luôn giao dịch tiền!
- **`recordSecurityEvent` (`Propagation.REQUIRES_NEW` + `try/catch`):** Dùng khi **đăng nhập sai (`401`)** hoặc **bị chặn quyền (`403`)**. Phải chạy trên transaction riêng để dù request bị từ chối thì dấu vết an ninh vẫn được ghi lại vào `audit_log`!

---

## 4. Phía Frontend React (Slice 1) làm gì?
- **[AuthContext.tsx](../../frontend/src/auth/AuthContext.tsx):** Lưu JWT ngắn hạn trong `sessionStorage` (tự xóa khi đóng tab). Khi bạn nhấn `F5` tải lại trang, `useEffect` tự gọi `GET /api/v1/auth/me` để kiểm tra thẻ JWT còn hạn không.
- **[client.ts](../../frontend/src/api/client.ts):** Axios Interceptor tự động gắn `Authorization: Bearer <token>` vào mọi API request và dịch mã lỗi `errorCode` từ Backend sang tiếng Việt dễ hiểu.
- **2 Cổng tách biệt nhưng chung 1 project:** `/customer/*` chặn tài khoản `ADMIN`; `/admin/*` chặn tài khoản `CUSTOMER` (và kể cả có lách UI gọi API trực tiếp bằng Postman thì Backend vẫn chặn cứng `403`!).

---

👉 **Xong Task 3 rồi!** Tích `[x]` vào Task 3 trong [00-study-roadmap.md](./00-study-roadmap.md) và chuyển sang **[Task 4 – Quy trình Tài khoản, Sổ cái kép & Nạp tiền mô phỏng (Slice 2)](./task-04-ledger-account-deposit.md)** nhé!
