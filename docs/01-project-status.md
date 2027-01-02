# 01 – Trạng thái Dự án & Nhật ký Quyết định (Project Status)

> **Cập nhật lần cuối:** 2027-01-02  
> **Phase hiện tại:** Phase 2 – Release 1 MVP (**Đã hoàn tất & đẩy lên GitHub: Release 1 `5830e7c` + bộ 3 Custom BAP Skills**)  
> **Bước tiếp theo (chờ tín hiệu từ PO):** Tạm dừng ở Release 1 để kiểm thử thực tế, Demo & ôn tập 7 Task; sẽ bắt đầu thiết kế Phase 3 – Release 2 khi Project Owner sẵn sàng

---

## 1. Tổng quan trạng thái các Phase

| Phase | Nội dung chính | Trạng thái |
|---|---|---|
| Initial Review | Phân tích Master Prompt, review kỹ thuật độc lập bởi Codex, tổng hợp rủi ro & câu hỏi PO | **Hoàn thành** |
| **Phase 0 – Foundation** | Khởi tạo Git, tạo 7 file nền tảng, xác minh `AGENTS.md`, push commit `bfe0d31` lên GitHub | **Hoàn thành** |
| **Phase 1 – System Design** | Hoàn thiện `ADR-001`..`ADR-004`, `03-database-erd.md`, `04-api-contract.md`, Compatibility Matrix + Review độc lập bởi Codex + PO chốt 4 quyết định cuối | **Hoàn thành** |
| **Phase 2 – Release 1 MVP** | Triển khai đầy đủ 6 module (`identity`, `customer`, `account`, `transaction`, `ledger`, `audit`) + 2 Portal React + 36/36 tests + Postman + README + 7 Task tự học | **Hoàn thành (đã push `5830e7c` lên GitHub)** |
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

## 3. Các quyết định bổ sung đã chốt khi nghiệm thu Phase 1 (2026-12-31)

1. **MySQL 9.2.0 (`1A`):** Giữ nguyên MySQL Community Server `9.2.0` đang chạy sẵn cổng `3306` trên máy cục bộ và kiểm chứng thực nghiệm Flyway + Hibernate `validate` + Integration Tests trên `bap_test` trong Slice 0.
2. **Quyền `ADMIN` xem giao dịch (`2 Có`):** Cho phép `ADMIN` xem `GET /api/v1/transactions` và `GET /api/v1/transactions/{id}` trong Backoffice Portal R1.
3. **Chống lộ ID / IDOR Detail (`3A`):** Trả `404 Not Found` cho truy vấn chi tiết tài khoản/giao dịch thuộc khách hàng khác; giữ `403 Forbidden` + Audit `ACCESS_DENIED_403` cho sai role hoặc cố chuyển tiền từ tài khoản người khác.
4. **Hoàn tác tài khoản bị khóa (`4A`):** Từ chối hoàn tác (`ACCOUNT_FROZEN`) nếu tài khoản liên quan đang `FROZEN` (Admin phải mở khóa trước).
5. **Quy ước chú thích code (PO yêu cầu 2026-12-31):** Luôn viết chú thích tiếng Anh rõ ràng ngay trong code (giải thích *vì sao* viết từng đoạn quan trọng) và ghi bài giải thích tiếng Việt vào `docs/bap-learning-notes.md`.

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
| 2026-12-29 | `APPROVED: Phase 0` – Khởi tạo Git tại `D:\BAP`, tạo 7 file nền tảng, tinh chỉnh `AGENTS.md`, commit & push lên `origin/main` (`bfe0d31`) | Hồ Minh Triết | Hoàn thành |
| 2026-12-31 | `APPROVED: Task 1A + 1B` – Tạo `ADR-001`..`ADR-004`, `docs/03-database-erd.md`, `docs/04-api-contract.md`, review bởi `codex_ask` và cập nhật `docs/bap-learning-notes.md` | Hồ Minh Triết | Hoàn thành |
| 2026-12-31 | `APPROVED: Phase 1 Commit/Push + Task 2 (Slice 0)` – Chốt `1A, 2 Có, 3A, 4A`, commit & push Phase 1 (`e9cd72a`), cấu hình JDK 21 và khởi tạo Walking Skeleton `backend/` + `frontend/` kết nối MySQL 9.2.0 | Hồ Minh Triết | Hoàn thành (push `e03a2fc`) |
| 2027-01-02 | `APPROVED: Cách A` – Đổi quy ước chú thích code sang tiếng Việt, dịch 48 file Java + toàn bộ Frontend, gỡ `scripts/save.sql`, commit & push Slice 1 (`b70663d`) và triển khai Slice 2 (`ledger`, `account`, `transaction` Deposit/Idempotency + UI 2 Cổng) | Hồ Minh Triết | Hoàn thành (commit `107ac41`, study `24bf67f`) |
| 2027-01-02 | `APPROVED: Slice 3` – Triển khai Chuyển tiền nội bộ VND, Khóa chống Deadlock tăng dần, Hoàn tác `Reversal` (Backend + IT), Test đa luồng 10 thread & Audit Rollback + Tab Chuyển tiền UI + `task-06-transfer-and-reversal.md` | Hồ Minh Triết | Hoàn thành (chưa commit Slice 3) |
| 2027-01-02 | `APPROVED: Slice 4` – Hoàn thiện Lịch sử giao dịch, Admin Sổ cái kép/Đối soát & Audit Log (Backend + `Slice4HistoryLedgerAuditIT` + 2 Portal React), Postman Collection v2.1, README Demo & `task-07-history-and-portals.md` | Hồ Minh Triết | Hoàn thành (36/36 tests PASS, push `5830e7c`) |
| 2027-01-02 | `APPROVED: Push Release 1 + Create & Push 3 Custom BAP Skills` – Đẩy toàn bộ Release 1 (`5830e7c`) lên `origin/main`, tạo, xác minh qua `codex_ask` và đẩy bộ 3 Skills tại `.agents/skills/{bap-architecture,bap-financial-ledger,bap-api-contract}/SKILL.md` | Hồ Minh Triết | Hoàn thành (đã push lên `origin/main`) |
