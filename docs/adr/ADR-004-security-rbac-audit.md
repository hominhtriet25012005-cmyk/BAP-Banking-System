# ADR-004: Xác thực JWT, Ma trận Phân quyền (RBAC) & Chính sách Kiểm toán (Audit)

- **Trạng thái:** Approved (2026-12-31)
- **Ngày:** 2026-12-31
- **Phạm vi:** Release 1 – Core Banking MVP

---

## 1. Bối cảnh (Context)

BAP Bank vận hành 2 giao diện (**Customer Portal** và **Backoffice Portal**) kết nối chung 1 Backend API. Việc ẩn menu trên React chỉ phục vụ trải nghiệm người dùng; Backend bắt buộc phải tự xác thực danh tính, kiểm tra vai trò (**RBAC**), kiểm tra quyền sở hữu tài nguyên (**IDOR protection**) và ghi nhận đầy đủ nhật ký kiểm toán (**Audit Log**) cho cả giao dịch tài chính lẫn sự kiện an ninh.

---

## 2. Quyết định Kiến trúc (Decision)

### 2.1. Xác thực & JWT (Release 1)
- **Mật khẩu:** Băm bằng `BCryptPasswordEncoder` (strength = `10` trong prod/dev; có thể cấu hình riêng cho test). Tuyệt đối không lưu hoặc log mật khẩu gốc.
- **Khởi tạo User R1:**
  - `CUSTOMER`: Tự đăng ký công khai qua Customer Portal (`POST /api/v1/auth/register`), tự động tạo bản ghi `user_account` (`ROLE_CUSTOMER`) + `customer_profile`.
  - `ADMIN`: Tạo mặc định qua cơ chế bootstrap/seed an toàn (đọc email/password từ biến môi trường hoặc file cấu hình local bị `.gitignore`, không hardcode mật khẩu thật vào Git).
- **JWT Access Token (Stateless):**
  - Thuật toán ký: `HMAC-SHA256` (`HS256`) dùng khóa bí mật tối thiểu 256-bit nạp qua cấu hình môi trường (`BAP_JWT_SECRET`).
  - Thời hạn sống (TTL): **30 phút** (ngắn hạn, giảm thiểu rủi ro khi chưa có blacklist ở R1).
  - Claims chuẩn: `sub` (`userId`), `email`, `roles` (`["ROLE_CUSTOMER"]` hoặc `["ROLE_ADMIN"]`), `iss` (`"bap-bank"`), `aud` (`"bap-api"`), `iat`, `exp`, `jti`.
  - **Phạm vi hoãn sang Release 2:** Refresh Token, thu hồi token chủ động (logout blacklist), MFA.

### 2.2. Ma trận Phân quyền (RBAC Permission Matrix – Release 1)

| Nhóm chức năng | Thao tác nghiệp vụ | `PUBLIC` | `CUSTOMER` | `ADMIN` | Quy tắc kiểm tra sở hữu (*Ownership / IDOR*) |
|---|---|:---:|:---:|:---:|---|
| **Auth** | Đăng ký tài khoản khách hàng | ✅ | ❌ | ❌ | Tạo mới user có role `CUSTOMER` |
| **Auth** | Đăng nhập lấy JWT | ✅ | ✅ | ✅ | Kiểm tra mật khẩu & trạng thái user `ACTIVE` |
| **Auth** | Xem thông tin phiên hiện tại (`/me`) | ❌ | ✅ | ✅ | Chỉ trả thông tin của chính `principal` trong JWT |
| **Customer** | Xem / cập nhật hồ sơ cá nhân | ❌ | ✅ | ❌ | Chỉ được sửa hồ sơ gắn với chính `userId` của mình |
| **Customer** | Xem danh sách & chi tiết khách hàng | ❌ | ❌ | ✅ | Chỉ `ADMIN` (Backoffice Portal) |
| **Account** | Mở tài khoản ngân hàng mới | ❌ | ✅ | ❌ | Gắn trực tiếp vào `customerId` của user đang đăng nhập |
| **Account** | Xem danh sách tài khoản & số dư của mình | ❌ | ✅ | ❌ | Lọc bắt buộc theo `customerId` của user |
| **Account** | Xem toàn bộ tài khoản khách hàng | ❌ | ❌ | ✅ | Chỉ `ADMIN` |
| **Account** | Khóa (`FROZEN`) / Mở khóa (`ACTIVE`) tài khoản | ❌ | ❌ | ✅ | Chỉ `ADMIN`; không cho phép khóa lại tài khoản đã khóa vô nghĩa |
| **Transaction** | Nạp tiền mô phỏng (`DEPOSIT`) | ❌ | ❌ | ✅ | Chỉ `ADMIN`; số tiền `1.000 – 50.000.000 VND`, bắt buộc `Idempotency-Key` |
| **Transaction** | Chuyển tiền nội bộ (`TRANSFER`) | ❌ | ✅ | ❌ | **Bắt buộc** kiểm tra `sourceAccount.customerId == currentCustomerId`; cấm tự chuyển vào chính cùng 1 tài khoản |
| **Transaction** | Xem lịch sử giao dịch của tài khoản | ❌ | ✅ | ✅ | `CUSTOMER` chỉ xem được giao dịch liên quan tài khoản **của chính mình**; `ADMIN` xem toàn hệ thống |
| **Transaction** | Hoàn tác giao dịch (`REVERSAL` – R1 Backend Service) | ❌ | ❌ | ✅ *(Service)* | R1 triển khai ở tầng Backend Service + Integration Test (UI hoãn sang R2) |
| **Ledger & Audit** | Xem Sổ cái (`Journal`/`Posting`) & `Audit Log` | ❌ | ❌ | ✅ | Chỉ `ADMIN` (chỉ đọc – read-only) |

### 2.3. Chính sách Kiểm toán (`Audit Log` – Release 1)

Phân tách rạch ròi **2 chế độ giao dịch ghi Audit** để vừa đảm bảo toàn vẹn tài chính vừa không làm mất dấu vết sự kiện an ninh:

| Nhóm sự kiện | Các hành động cụ thể trong R1 | Cơ chế Transaction | Hành vi khi ghi Audit lỗi |
|---|---|---|---|
| **1. Giao dịch tài chính thành công** | `DEPOSIT_COMPLETED`, `TRANSFER_COMPLETED`, `REVERSAL_COMPLETED` | **Đồng bộ trong cùng TX** (`Propagation.MANDATORY`) | **Rollback toàn bộ giao dịch tiền** (không chấp nhận tiền đã chuyển mà thiếu dấu vết kiểm toán). |
| **2. Thao tác quản trị trạng thái tài khoản** | `ACCOUNT_FROZEN`, `ACCOUNT_UNFROZEN` | **Đồng bộ trong cùng TX** với cập nhật `bank_account.status` (`Propagation.MANDATORY`, lấy row lock `FOR UPDATE` trên `bank_account`) | **Rollback thao tác khóa/mở khóa** để trạng thái và audit luôn khớp nhau. |
| **3. Sự kiện bảo mật / từ chối truy cập** | `LOGIN_FAILED`, `ACCESS_DENIED_403` | **Transaction ngắn riêng biệt gọi sau khi nghiệp vụ/filter kết thúc** (gọi `AuditFacade` qua Spring proxy, **không** lồng `REQUIRES_NEW` khi outer TX đang giữ DB connection để tránh cạn connection pool) | Dùng quy tắc thống nhất ghi **đúng 1 lần** cho mỗi `403` qua Filter/`AccessDeniedHandler`/Method Security. Nếu DB ghi security audit gặp sự cố, vẫn giữ nguyên HTTP `401`/`403` và ghi log vận hành đã lọc dữ liệu nhạy cảm. |

**Quy tắc bảo mật dữ liệu Audit & Lỗi API:**
- Bảng `audit_log` chỉ hỗ trợ `INSERT`/`SELECT` cho `bap_app` (kèm trigger chặn `UPDATE`/`DELETE` tương tự sổ cái để bảo vệ tính trung thực của nhật ký).
- Không bao giờ ghi mật khẩu, JWT, hay stack trace vào `audit_log.metadata_json` hoặc response lỗi API.
- Response lỗi `401`/`403` trả về thông điệp thống nhất theo chuẩn Problem Details, không tiết lộ tài khoản tồn tại hay không khi đăng nhập sai.

---

## 3. Lợi ích, Hạn chế & Đánh đổi

- **Lợi ích:** Chặn đứng lỗi leo thang đặc quyền và IDOR ngay từ tầng Backend; cân bằng giữa tính nguyên tử của giao dịch tiền với nhu cầu bắt buộc phải giữ lại log cho các pha bị từ chối (`401`/`403`).
- **Hạn chế:** Với JWT stateless không có blacklist trong R1, một token hợp lệ sẽ vẫn dùng được tối đa cho đến khi hết hạn 30 phút sau khi người dùng đăng xuất trên trình duyệt (đã được giảm thiểu bằng TTL ngắn và sẽ bổ sung Refresh Token + revocation ở R2).

---

## 4. Cách Kiểm chứng (Verification)

1. **Security Integration Tests:**
   - Gọi API không có JWT → `401 Unauthorized`.
   - `CUSTOMER` gọi API nạp tiền, khóa tài khoản, xem Ledger hoặc xem Audit Log của `ADMIN` → `403 Forbidden` + có bản ghi `ACCESS_DENIED_403` trong `audit_log`.
   - `CUSTOMER A` cố xem chi tiết tài khoản/giao dịch của `CUSTOMER B` → `404 Not Found` (chống lộ ID tồn tại); cố chuyển tiền từ tài khoản của `CUSTOMER B` → `403 Forbidden` + bản ghi `ACCESS_DENIED_403` trong `audit_log`.
   - Đăng nhập sai mật khẩu → `401 Unauthorized` + có bản ghi `LOGIN_FAILED` trong `audit_log` (không lộ password).
   - `ADMIN` khóa/mở khóa tài khoản → cập nhật trạng thái + có bản ghi `ACCOUNT_FROZEN`/`ACCOUNT_UNFROZEN`.
2. **Rollback Audit Test:** Giả lập lỗi ghi `audit_log` trong giao dịch chuyển tiền → xác nhận toàn bộ tiền và sổ cái đều rollback.
