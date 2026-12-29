# 01 – Trạng thái Dự án & Nhật ký Quyết định (Project Status)

> **Cập nhật lần cuối:** 2026-12-29  
> **Phase hiện tại:** Phase 0 – Foundation & Governance (Đang hoàn tất bước khởi tạo nền tảng)  
> **Release mục tiêu tiếp theo:** Release 1 – Core Banking MVP (chưa bắt đầu thiết kế chi tiết/code)

---

## 1. Tổng quan trạng thái các Phase

| Phase | Nội dung chính | Trạng thái |
|---|---|---|
| Initial Review | Phân tích Master Prompt, review kỹ thuật độc lập bởi Codex, tổng hợp rủi ro & câu hỏi PO | **Hoàn thành** |
| **Phase 0 – Foundation** | Khởi tạo Git, tạo 7 file nền tảng (`AGENTS.md`, `README.md`, `.gitignore`, `.editorconfig`, `docs/00..02`), xác minh nạp `AGENTS.md`, rà soát môi trường máy cục bộ | **Đang hoàn tất** |
| Phase 1 – System Design | Nghiên cứu sâu & phê duyệt `02-bap-principles.md`, viết ADR-001..004, thiết kế ERD, API Contract, chốt Compatibility Matrix, đề xuất Custom BAP Skills | Chưa bắt đầu (chờ duyệt) |
| Phase 2 – Release 1 MVP | Triển khai 6 module & 2 Portal theo Vertical Slices (Slice 0 → Slice 4) | Chưa bắt đầu |
| Phase 3 – Release 2 | Banking Depth (Maker–Checker, Savings, Teller/Manager) | Chưa bắt đầu |
| Phase 4 – Release 3 | Enterprise Banking (Loan, Reporting, Auditor) | Chưa bắt đầu |

---

## 2. Các quyết định nghiệp vụ & kiến trúc đã được Project Owner phê duyệt (2026-12-29)

Các mục dưới đây đã chuyển từ trạng thái **OPEN** sang **DECIDED (R1 Baseline)**:

| Hạng mục | Quyết định chính thức của Project Owner |
|---|---|
| **Khởi tạo User R1** | `ADMIN` mặc định tạo qua seed/migration an toàn; `CUSTOMER` tự đăng ký qua Customer Portal (cho phép fixture riêng ở dev/test). |
| **Nạp tiền mô phỏng** | Chỉ `ADMIN` thực hiện qua Backoffice Portal (không cho `CUSTOMER` tự nạp). |
| **Quyền `ADMIN` R1** | Xem danh sách khách hàng & tài khoản, nạp tiền mô phỏng, khóa/mở khóa tài khoản, xem Sổ cái (Ledger) và Audit Log. |
| **JWT R1** | Access Token ngắn hạn (stateless); hoãn Refresh Token & blacklist sang Release 2. |
| **Reversal R1** | Triển khai ở **Backend (Domain/Service) + Integration Test** trong R1 (hoãn UI sang R2); chỉ hoàn tác toàn phần **1 lần**, từ chối nếu tài khoản nhận không đủ số dư. |
| **Mô hình Simulated Deposit** | Phát hành qua tài sản mô phỏng (`DEBIT SIMULATED_CASH` / `CREDIT CUSTOMER_DEPOSIT_LIABILITY`), không dùng quỹ cấp vốn hữu hạn. |
| **Hạn mức giao dịch R1** | Hạn mức tĩnh cấu hình ở Backend cho mỗi lần nạp/chuyển: tối thiểu **`1.000 VND`**, tối đa **`50.000.000 VND`**; hạn mức theo ngày/đa tầng để sang R2. |
| **Balance Projection & Locking** | Thuộc sở hữu của module **`Ledger`**; chuẩn hóa thứ tự khóa **`Account → Ledger`** theo `account_id` tăng dần. |
| **Bảo vệ bất biến Ledger R1** | **Application Single Writer** + **DB runtime grants (`SELECT`/`INSERT` only)** + **`BEFORE UPDATE`/`BEFORE DELETE` triggers**; không dùng Stored Procedure ở R1 (ghi nhận đánh đổi trong ADR). |
| **Foreign Key xuyên module** | **Không dùng FK xuyên module**; chỉ dùng FK nội bộ trong cùng 1 module, kiểm tra tham chiếu liên module qua Public Facade trong cùng transaction. |
| **Audit R1** | Ghi đồng bộ trong cùng TX cho giao dịch tài chính thành công (Nạp tiền, Chuyển tiền, Hoàn tác); ghi Audit vận hành/an ninh cho đăng nhập thất bại, truy cập trái phép (`403`) và thao tác Admin (khóa/mở khóa tài khoản). |
| **Idempotency R1** | Claim + complete trong cùng 1 TX; lỗi nghiệp vụ (`INSUFFICIENT_FUNDS`, `ACCOUNT_FROZEN`) **rollback và giải phóng key**; Frontend sinh key mới cho mỗi hành động xác nhận mới; **retention = 24 giờ**. |
| **GitHub Actions CI** | Cho phép dùng **MySQL service container** (ghim phiên bản khớp local) trên CI; máy local giữ nguyên MySQL native. |
| **Quy tắc `AGENTS.md`** | 1 file duy nhất ở root, giữ gọn dưới **15 KB** (an toàn dưới ngưỡng 24 KB của Antigravity và 32 KiB của Codex). |

---

## 3. Các hạng mục OPEN còn lại (cần chốt ở Phase 1 – System Design)

1. **Nội dung chính thức 10 nguyên lý BAP** (hiện mới ở bản dự thảo `docs/02-bap-principles.md`).
2. **Chart of Accounts chi tiết** (mã tài khoản sổ cái, quy ước normal balance cho `SIMULATED_CASH`, `CUSTOMER_DEPOSIT_LIABILITY`, mở rộng R2/R3).
3. **ERD & Database Schema chi tiết** cho 6 module R1 (cột thời gian `DATETIME(6)` UTC, chuẩn hóa kiểu khóa chính, cấu trúc bảng Idempotency & Audit).
4. **Chiến lược Deadlock Retry & Ambiguous Commit chi tiết** (isolation level MySQL, số lần retry, backoff/jitter, HTTP status khi hết deadline mà chưa rõ trạng thái commit).
5. **Ma trận phân quyền (RBAC Matrix) chi tiết** theo từng endpoint và tài nguyên cho `CUSTOMER` và `ADMIN`.
6. **API Contract v1** (URL design, DTO, Problem Details, OpenAPI → TypeScript codegen pipeline).
7. **Compatibility Matrix phiên bản thực tế** (đặc biệt kiểm chứng tương thích với phiên bản MySQL cục bộ trước khi khởi tạo `backend/` và `frontend/`).

---

## 4. Trạng thái môi trường cục bộ đã kiểm chứng (Read-Only – 2026-12-29)

| Thành phần | Trạng thái thực tế trên máy | Đánh giá & hành động cần thiết |
|---|---|---|
| **Workspace `D:\BAP`** | Đã khởi tạo Git (nhánh `main`), có 7 file Phase 0 | Đạt yêu cầu Phase 0 (chưa commit, chờ duyệt). |
| **Java / JDK** | PATH hiện trỏ tới **`jdk-23` (`23.0.1`)**. Trong `C:\Users\APC\.jdks\` đã có **`jbr-21.0.11`** (JetBrains Runtime 21) và `ms-17.0.20.1`. | **Cần xử lý trước Phase 2:** Chuyển `JAVA_HOME`/PATH (hoặc cài Temurin/Oracle **JDK 21 LTS** chuẩn) để khớp LOCKED Java 21 LTS cho cả IntelliJ, Maven Wrapper và terminal. |
| **Maven** | Chưa có `mvn` trên PATH | Dùng **Maven Wrapper (`mvnw.cmd`)** khi khởi tạo `backend/` ở Phase 2 (tự ghim phiên bản Maven nhất quán). |
| **MySQL Server** | Tìm thấy thư mục **`C:\Program Files\MySQL\MySQL Server 9.2`** và **`MySQL Workbench 8.0 CE`**; chưa có `mysql` trên PATH và chưa thấy Windows service tên `*mysql*` đang chạy/đăng ký. | **Rủi ro tương thích cần xác minh sớm:** MySQL **9.2** là bản Innovation (không phải 8.0/8.4 LTS). Cần kiểm tra cấu hình thực tế của MySQL Server 9.2 (dịch vụ chạy, cổng 3306, tương thích Flyway + Hibernate + Connector/J + GitHub Actions image `mysql:9.2`), hoặc cân nhắc dùng MySQL 8.4 LTS nếu có vấn đề tương thích. |
| **Node.js / npm** | `node v24.16.0`, `npm 11.13.0` | Đã sẵn sàng; cần kiểm tra tương thích với Vite + OpenAPI TS generator trước khi khởi tạo `frontend/`. |
| **Git / GitHub CLI** | `git 2.45.1`, `gh 2.103.3` | Đã sẵn sàng; chưa gắn remote GitHub `BAP-Banking-System`. |

---

## 5. Rủi ro kỹ thuật đang theo dõi

- **Cao:** Tương thích **MySQL Server 9.2** với bộ `Spring Boot + Flyway + Hibernate + Connector/J` và lệch **JDK 23 vs JDK 21** trên PATH cục bộ.
- **Cao:** Ranh giới commit mơ hồ (*Ambiguous Commit*) và đảm bảo không trừ tiền hai lần khi timeout lúc `COMMIT`.
- **Cao:** Sai lệch timezone giữa JVM `Asia/Ho_Chi_Minh`, JDBC Connector/J và MySQL UTC.
- **Trung bình:** Tranh chấp khóa trên tài khoản `SIMULATED_CASH` khi có nhiều lệnh nạp mô phỏng đồng thời (giảm thiểu bằng cách không cập nhật khóa nóng projection cho contra account ở R1, tính lại khi đối soát).

---

## 6. Nhật ký phê duyệt (Approval Log)

| Ngày | Phạm vi được phê duyệt | Người phê duyệt | Trạng thái thực hiện |
|---|---|---|---|
| 2026-12-29 | `APPROVED: Phase 0` – Khởi tạo Git tại `D:\BAP` và tạo đúng 7 file nền tảng Phase 0 (`AGENTS.md`, `README.md`, `.gitignore`, `.editorconfig`, `docs/00-project-vision.md`, `docs/01-project-status.md`, `docs/02-bap-principles.md`) + kiểm chứng `AGENTS.md` | Hồ Minh Triết | Đã thực hiện (chưa commit) |
