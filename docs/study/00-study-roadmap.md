# Lộ trình Tự học Nghiệp vụ Ngân hàng & Code BAP Bank (Study Roadmap)

> **Chủ sở hữu:** Hồ Minh Triết  
> **Cách dùng:** Đọc lần lượt từ **Task 1 → Task 7** (mỗi bài chỉ mất 10–15 phút). Mở file trong **VS Code** rồi bấm **`Ctrl + Shift + V`** để xem đẹp toàn bộ **sơ đồ quy trình ngân hàng** và bảng so sánh!  
> *(Nếu VS Code chưa hiển thị hình vẽ Mermaid trong Preview, cài thêm extension miễn phí **Markdown Preview Mermaid Support** hoặc xem trực tiếp trên GitHub — GitHub tự vẽ sẵn Mermaid 100%!)*

---

## 1. Bức tranh tổng thể: "Tòa nhà Ngân hàng BAP Bank" vận hành ra sao?

Hãy tưởng tượng toàn bộ ứng dụng Spring Boot (`backend/`) là **1 tòa nhà ngân hàng** gồm 2 cửa vào (**Cổng Khách Hàng** & **Cổng Quản Trị**) và **6 phòng chức năng kín** bên trong:

```mermaid
flowchart TD
    CUST["Khách hàng (Customer Portal - localhost:5173/customer)"]
    ADMIN["Quản trị viên (Backoffice Portal - localhost:5173/admin)"]

    GATE["Cổng Bảo vệ & Thẻ JWT (Module: identity)"]
    CUS_DEPT["Quầy Hồ sơ Khách hàng (Module: customer)"]
    ACC_DEPT["Quầy Quản lý Tài khoản (Module: account)"]
    TX_DESK["Giao dịch viên Điều phối (Module: transaction)"]
    LEDGER_VAULT["Phòng Kế toán & Sổ cái kép (Module: ledger)"]
    AUDIT_CAM["Phòng Camera Kiểm toán (Module: audit)"]

    CUST --> GATE
    ADMIN --> GATE

    GATE -- "Đăng ký mới / Hồ sơ" --> CUS_DEPT
    GATE -- "Mở TK / Xem số dư / Khóa TK" --> ACC_DEPT
    GATE -- "Nạp tiền / Chuyển tiền" --> TX_DESK
    GATE -- "Đăng nhập sai / Bị chặn 403" --> AUDIT_CAM

    CUS_DEPT -- "Tạo tài khoản đăng nhập" --> GATE
    ACC_DEPT -- "Kiểm tra khách hàng" --> CUS_DEPT
    ACC_DEPT -- "Mở sổ cái & Đọc số dư" --> LEDGER_VAULT
    ACC_DEPT -- "Ghi log Khóa/Mở khóa" --> AUDIT_CAM

    TX_DESK -- "1. Khóa & Kiểm tra tài khoản" --> ACC_DEPT
    TX_DESK -- "2. Ghi Sổ cái kép & Cộng/Trừ số dư" --> LEDGER_VAULT
    TX_DESK -- "3. Ghi Camera Giao dịch thành công" --> AUDIT_CAM
```

---

## 2. Checklist Theo dõi Tiến độ Tự học (Tích `[x]` khi bạn đã hiểu!)

| Thứ tự | Trạng thái | File tài liệu | Trọng tâm nghiệp vụ & tính chất code | Gắn với Slice |
|---|:---:|---|---|---|
| **Task 1** | `[ ]` | [task-01-banking-glossary.md](./task-01-banking-glossary.md) | **Từ điển Thuật ngữ Ngành Ngân hàng & Backend (Giải thích sâu):** Định nghĩa đời thường, ví dụ ngân hàng, "nếu không có thì gặp lỗi gì?", chỉ thẳng file code thật. | Toàn dự án |
| **Task 2** | `[ ]` | [task-02-architecture-and-modules.md](./task-02-architecture-and-modules.md) | **Kiến trúc BAP & Tính chất tổ chức code:** Vì sao không code kiểu sinh viên? Sơ đồ tầng Clean Architecture, Spring Modulith, ArchUnit, Flyway & tách 2 DB / 2 user MySQL. | Phase 0–1, Slice 0 |
| **Task 3** | `[ ]` | [task-03-auth-jwt-rbac-audit.md](./task-03-auth-jwt-rbac-audit.md) | **Quy trình An ninh Ngân hàng:** Sơ đồ Đăng ký, Đăng nhập JWT, Phân quyền RBAC, chống IDOR & Camera Kiểm toán `Audit Log` (kèm đọc code thật). | Slice 1 |
| **Task 4** | `[ ]` | [task-04-ledger-account-deposit.md](./task-04-ledger-account-deposit.md) | **Quy trình Tài khoản, Sổ cái kép & Nạp tiền mô phỏng:** Sơ đồ mở tài khoản, vòng đời `ACTIVE/FROZEN`, hạch toán Nợ/Có, Đối soát & 3 lớp khóa bất biến. | Slice 2 |
| **Task 5** | `[ ]` | [task-05-concurrency-locking-idempotency.md](./task-05-concurrency-locking-idempotency.md) | **Quy trình Giao dịch An toàn & Thực hành MySQL:** Sơ đồ chống bấm đúp `Idempotency-Key`, khóa bi quan chống Deadlock, Retry ngoài TX, 7 bài thực hành MySQL Workbench & 12 câu phỏng vấn. | Slice 2 → Slice 3 |
| **Task 6** | `[ ]` | [task-06-transfer-and-reversal.md](./task-06-transfer-and-reversal.md) | **Quy trình Chuyển tiền nội bộ VND & Hoàn tác (`Reversal`):** Sơ đồ chuyển tiền Scalar Lookup → khóa ID tăng dần chống Deadlock, sơ đồ Hoàn tác `DEPOSIT`/`TRANSFER`, rollback khi lỗi Audit & 3 câu hỏi phỏng vấn đinh. | Slice 3 |
| **Task 7** | `[ ]` | [task-07-history-and-portals.md](./task-07-history-and-portals.md) | **Lịch sử giao dịch, Xem Sổ cái kép/Đối soát & Audit Log trên 2 Portal, Postman Collection & Bảo vệ Release 1 MVP.** | Slice 4 |

---

## 3. Gợi ý cách học hiệu quả nhất cho sinh viên mới ra trường

1. **Đọc Task 1 trước** để khi thấy mấy từ như `Liability`, `Idempotency`, `Pessimistic Lock`, `Facade`, `Propagation` không còn bị "khớp".
2. **Đọc Task 2 → Task 3 → Task 4 → Task 5**, vừa đọc sơ đồ vừa bấm mở thẳng file Java/React được gắn link trong bài *(tất cả file code hiện đã có **chú thích tiếng Việt** bên trong!)*.
3. **Làm bài thực hành MySQL Workbench ở cuối Task 5:** Bấm nút trên web `http://localhost:5173` rồi chạy SQL xem dữ liệu nhảy thật trong 10 bảng MySQL — làm 1 lần là nhớ suốt đời!
