# BAP Digital Banking System (BAP Bank)

> **Tuyên bố mô phỏng:** BAP Bank là hệ thống ngân hàng số **mô phỏng hoàn toàn** phục vụ mục đích nghiên cứu kiến trúc phần mềm, học tập và xây dựng Portfolio. Hệ thống **không sử dụng tiền thật**, không kết nối tài khoản ngân hàng thật và không lưu trữ thông tin định danh thật.

## Tổng quan đề tài

- **Tên đề tài:** Thiết kế và xây dựng hệ thống website ngân hàng số mô phỏng áp dụng mô hình tổ chức kiến trúc **BAP (Banking Architecture Pattern)** bằng công nghệ **Java Spring Boot** và **ReactJS**.
- **Chủ dự án (Project Owner):** Hồ Minh Triết.
- **Phương pháp phát triển:** AI-Assisted Software Development (Antigravity/Gemini làm Orchestrator + OpenAI Codex làm Technical Agent qua MCP, dưới cơ chế kiểm soát **Approval Gate**).
- **Mục tiêu:**
  - Nghiên cứu và thực hành kiến trúc phần mềm hiện đại (DDD, Clean Architecture, Modular Monolith, SOLID, Event-Driven khi phù hợp).
  - Nâng cao năng lực Java Backend & Fullstack Engineering với các bài toán tài chính lõi (sổ cái kép, đồng thời, idempotency, kiểm toán).
  - Giải thích trực quan các khái niệm kỹ thuật phần mềm thông qua tổ chức và nghiệp vụ ngân hàng.

## Kiến trúc BAP (Banking Architecture Pattern)

BAP là phương pháp tổ chức kiến trúc phần mềm lấy cảm hứng từ cách vận hành của ngân hàng thực tế (tham khảo **Vietcombank**, **Monzo Bank** và **BIAN Service Landscape**), phân chia hệ thống theo **Business Capability** và **Bounded Context** thay vì ánh xạ cứng theo phòng ban.

- **Kiến trúc Backend:** Modular Monolith (`Spring Modulith`) + DDD + Clean Architecture (`Package by Feature`), kiểm chứng ranh giới tự động bằng **Spring Modulith Verification** và **ArchUnit**.
- **Kiến trúc Frontend:** Một ứng dụng ReactJS + TypeScript với hai cổng giao diện: **Customer Portal** và **Backoffice Portal**, sinh kiểu tự động từ **OpenAPI Specification**.
- **Toàn vẹn tài chính:** Sổ cái kép bất biến (`Double-entry Ledger`), tiền tệ `VND` (`BigDecimal` / `DECIMAL(19,0)`), Local DB Transaction đồng bộ, Pessimistic Locking theo thứ tự xác định, Idempotency chống trùng giao dịch và đối soát số dư.

## Công nghệ cốt lõi

| Tầng | Công nghệ |
|---|---|
| Backend | Java 21 LTS, Spring Boot, Maven, Spring Security (JWT), Spring Data JPA/Hibernate, Spring Modulith, Bean Validation, Springdoc OpenAPI |
| Frontend | ReactJS, TypeScript, Vite, Material UI, React Router, TanStack Query, Axios, Recharts |
| Database | MySQL InnoDB (cục bộ, không yêu cầu container), Flyway Migration |
| Testing | JUnit, Mockito, Spring Boot Test, ArchUnit, Spring Modulith Verification, Postman, MySQL Test Database độc lập |
| CI/CD & Tooling | Git, GitHub, GitHub Actions, IntelliJ IDEA, VS Code, MySQL Workbench |

## Lộ trình phát triển (3 Release)

1. **Release 1 – Core Banking MVP (6 module):** `Identity & Access`, `Customer`, `Account`, `Transaction`, `Ledger`, `Audit` cùng Customer Portal & Backoffice Portal cơ bản (chuyển tiền nội bộ VND, nạp tiền mô phỏng qua Ledger, hoàn tác ở tầng Backend + Integration Test, Audit Log).
2. **Release 2 – Banking Depth:** `Approval`, `Savings`, `Administration`, `Notification`, vai trò Teller & Manager, Maker–Checker Workflow, gửi tiết kiệm & tính lãi, hạn mức giao dịch.
3. **Release 3 – Enterprise Banking:** `Loan`, `Reporting`, vai trò Auditor, lịch trả nợ, báo cáo tài chính, đối soát nâng cao và tối ưu hiệu năng.

## Cấu trúc tài liệu hiện tại (Phase 0)

- [AGENTS.md](./AGENTS.md): Bộ quy tắc vận hành dùng chung cho Antigravity và Codex.
- [docs/00-project-vision.md](./docs/00-project-vision.md): Tầm nhìn dự án, mục tiêu, phạm vi 3 Release và các quyết định đã khóa (LOCKED).
- [docs/01-project-status.md](./docs/01-project-status.md): Trạng thái triển khai hiện tại, các quyết định đã chốt, hạng mục còn mở (OPEN), trạng thái môi trường máy cục bộ và nhật ký phê duyệt.
- [docs/02-bap-principles.md](./docs/02-bap-principles.md): Nghiên cứu tham chiếu (Vietcombank, Monzo, BIAN) và dự thảo 10 nguyên lý kiến trúc BAP.

> *Hướng dẫn cài đặt, cấu hình, chạy hệ thống và kịch bản Demo sẽ được bổ sung sau khi khởi tạo Backend/Frontend ở các bước triển khai tiếp theo.*
