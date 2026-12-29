# 00 – Tầm nhìn Dự án (Project Vision)

> **Cập nhật lần cuối:** 2026-12-29  
> **Trạng thái:** Baseline Phase 0

---

## 1. Thông tin chung

- **Tên dự án:** BAP Digital Banking System
- **Tên sản phẩm:** BAP Bank
- **Repository:** `BAP-Banking-System` (Workspace cục bộ: `D:\BAP`)
- **Project Owner:** Hồ Minh Triết
- **Loại dự án:** Dự án Fullstack cá nhân (nghiên cứu kiến trúc & Portfolio)
- **Phương thức phát triển:** AI-Assisted Software Development (Antigravity/Gemini + OpenAI Codex qua MCP)

**Tuyên bố phạm vi mô phỏng:** Hệ thống chỉ phục vụ mục đích học tập, nghiên cứu kiến trúc và trình diễn kỹ thuật; tuyệt đối **không** xử lý tiền thật, tài khoản ngân hàng thật hay dữ liệu định danh cá nhân thật.

---

## 2. Mục tiêu cốt lõi

1. **Nghiên cứu kiến trúc phần mềm:** Thực hành có kỷ luật Modular Monolith, DDD, Clean Architecture, SOLID và kiểm chứng kiến trúc tự động (`Spring Modulith` + `ArchUnit`).
2. **Làm chủ nghiệp vụ tài chính kỹ thuật cao:** Triển khai đúng đắn sổ cái kép bất biến (`Double-entry Ledger`), kiểm soát đồng thời (`Pessimistic Locking`), chống trùng lặp (`Idempotency`), hoàn tác (`Reversal`) và đối soát số dư (`Reconciliation`).
3. **Nâng cao năng lực Fullstack:** Tích hợp chặt chẽ Java Spring Boot Backend, MySQL InnoDB và ReactJS + TypeScript (2 Portal dùng chung 1 codebase, OpenAPI codegen).
4. **Xây dựng Project Portfolio chất lượng cao:** Có tài liệu thiết kế rõ ràng, ADR ghi nhận đánh đổi kỹ thuật, automated test chạy trên MySQL thật và giải thích được khái niệm lập trình qua bài toán ngân hàng.

---

## 3. Bản chất của BAP (Banking Architecture Pattern)

- **BAP không phải** một chuẩn kiến trúc hay Design Pattern chính thức trong ngành phần mềm.
- **BAP là** cách tiếp cận tổ chức kiến trúc lấy cảm hứng từ mô hình vận hành ngân hàng thực tế (tham khảo **Vietcombank**, **Monzo Bank** và **BIAN Service Landscape**), ánh xạ sang các nguyên lý kỹ thuật đã được kiểm chứng:
  - Phân tách theo **Business Capability** và **Bounded Context** (không map cứng 1 phòng ban = 1 module).
  - Ranh giới module chặt chẽ, sở hữu dữ liệu độc lập (`Data Ownership`) và giao tiếp theo hợp đồng công khai (`Contract-Based Communication`).
  - Mọi quyết định kiến trúc quan trọng đều phải giải thích rõ: *lý do, lợi ích, hạn chế và phương pháp kiểm chứng*.

---

## 4. Tầm nhìn 12 Module & Lộ trình 3 Release

### Tầm nhìn dài hạn (12 module)
1. `Identity & Access`
2. `Customer`
3. `Account`
4. `Transaction`
5. `Ledger`
6. `Audit`
7. `Approval`
8. `Savings`
9. `Administration`
10. `Notification`
11. `Loan`
12. `Reporting`

### Lộ trình triển khai tăng trưởng (Incremental + Vertical Slice)

| Release | Trọng tâm | Module & Actors chính | Mục tiêu nghiệm thu |
|---|---|---|---|
| **Release 1 – Core Banking MVP** | Nền tảng ngân hàng lõi & chuyển tiền chính xác | **6 module:** Identity & Access, Customer, Account, Transaction, Ledger, Audit.<br>**Actors:** `CUSTOMER`, `ADMIN` (giới hạn). | Website Fullstack (2 Portal) hoạt động, nạp tiền mô phỏng qua Ledger, chuyển tiền nội bộ VND, reversal ở Backend + Integration Test, sổ cái cân bằng, Audit Log, test trên MySQL Test DB. |
| **Release 2 – Banking Depth** | Chiều sâu nghiệp vụ & kiểm soát nội bộ | Bổ sung `Approval`, `Savings`, `Administration`, `Notification`; vai trò `TELLER`, `MANAGER`. | Maker–Checker Workflow, hạn mức giao dịch nhiều tầng, gửi tiết kiệm & tính lãi, quản lý nhân viên/phòng ban, UI Reversal, Refresh Token. |
| **Release 3 – Enterprise Banking** | Tín dụng, báo cáo & đối soát | Bổ sung `Loan`, `Reporting`; vai trò `AUDITOR`. | Quản lý khoản vay, lịch trả nợ, báo cáo tài chính, đối soát tự động, tối ưu hiệu năng và EDA khi phù hợp. |

*(Redis, Message Broker, AI Assistant và Microservices chỉ là hướng mở rộng tùy chọn ngoài phạm vi MVP.)*

---

## 5. Các Quyết định Đã Khóa (LOCKED DECISIONS)

Các quyết định sau là **baseline chính thức** — không tranh luận lại trừ khi có bằng chứng rủi ro nghiêm trọng hoặc không tương thích kỹ thuật:

- **Stack cốt lõi:** Java 21 LTS + Spring Boot + Maven; ReactJS + TypeScript; MySQL InnoDB cục bộ (không yêu cầu container ở máy local).
- **Kiến trúc:** Modular Monolith + Spring Modulith; Monorepo; không dùng Microservices trong MVP.
- **Cách phát triển:** Incremental Development + Vertical Slice Development; 3 Release; 6 module trọng tâm trong Release 1; 2 Frontend Portal trong 1 React project.
- **Tiền tệ & thời gian:** Chỉ dùng **VND** trong MVP; `BigDecimal` trong Java; `DECIMAL(19,0)` cho số tiền VND đã ghi sổ; API truyền Decimal String; `Instant` lưu UTC và hiển thị theo `Asia/Ho_Chi_Minh`.
- **Quản trị thay đổi:** Mọi quyết định phạm vi, thiết kế, schema, tạo/sửa source code, commit/merge/push đều phải qua **Approval Gate** của Project Owner.

---

## 6. Quy tắc hợp tác AI Agents

- **Project Owner (Hồ Minh Triết):** Phê duyệt phạm vi, nghiệp vụ, kiến trúc và nghiệm thu.
- **Antigravity / Gemini (Orchestrator):** Phân tích nghiệp vụ, nghiên cứu, lập kế hoạch, thiết kế hệ thống, UI/UX, Frontend, review độc lập và điều phối Codex.
- **OpenAI Codex (Technical Agent):** Review kiến trúc, thiết kế DB, Backend, testing (Unit/Integration/Architecture), debugging và DevOps.
- Mọi bất đồng giữa hai AI phải được trình bày minh bạch cho Project Owner quyết định.
