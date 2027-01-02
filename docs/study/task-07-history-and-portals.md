# Task 7 – Lịch sử Giao dịch, Sổ cái kép trên Backoffice, Đối soát & Hoàn thiện Release 1 MVP

> **Gắn với:** Slice 4 *(Lát cắt cuối cùng hoàn thiện Release 1 – Core Banking MVP)*  
> **Mục tiêu bài học:** Hiểu vì sao một ngân hàng không chỉ cần "chuyển được tiền" mà bắt buộc phải có **3 màn hình minh bạch dữ liệu** (Lịch sử giao dịch, Sổ cái kép + Đối soát, Nhật ký kiểm toán), cách Backend chống lộ dữ liệu khi tra cứu (`IDOR 404`), cách phân trang ổn định, và cách test toàn bộ hệ thống bằng **Postman** lẫn **2 Portal React**.

---

## 1. Tại sao ngân hàng thật cần riêng 3 góc nhìn dữ liệu?

Khi người mới học code làm ứng dụng ví/ngân hàng, họ thường chỉ tạo **1 bảng `transactions`** rồi hiển thị cho cả khách lẫn admin. Trong ngân hàng thật (và kiến trúc **BAP**), dữ liệu lịch sử được tách thành **3 góc nhìn phục vụ 3 mục đích hoàn toàn khác nhau**:

| Góc nhìn | Bảng MySQL & Module | Ai được xem? | Trả lời câu hỏi nghiệp vụ gì? |
|---|---|---|---|
| **1. Lịch sử Giao dịch** | `banking_transaction` (`transaction`) | `CUSTOMER` *(chỉ của mình)* & `ADMIN` *(toàn hệ thống)* | *"Hôm nay tôi vừa chuyển bao nhiêu tiền cho ai? Giao dịch nạp/chuyển/hoàn tác lúc mấy giờ?"* |
| **2. Sổ cái kép & Đối soát** | `journal`, `posting`, `balance_projection` (`ledger`) | Chỉ `ADMIN` *(và `AUDITOR` ở R3)* | *"Tiền trong hệ thống có cân bằng `Tổng Nợ = Tổng Có` không? Quỹ `SIMULATED_CASH` có khớp 100% tổng số dư khách hàng không?"* |
| **3. Nhật ký Kiểm toán** | `audit_log` (`audit`) | Chỉ `ADMIN` *(và `AUDITOR` ở R3)* | *"Ai đã đăng nhập sai mật khẩu? Ai cố gọi API trái quyền (`403`)? Admin nào đã bấm khóa tài khoản lúc 14:30 với lý do gì?"* |

---

## 2. Sơ đồ Quy trình 1: Tra cứu Lịch sử Giao dịch & Chống IDOR (`404`)

Cả **Khách hàng** lẫn **Admin** đều gọi chung 2 endpoint:
- `GET /api/v1/transactions?accountId=...&type=...&from=...&to=...&page=0&size=10`
- `GET /api/v1/transactions/{transactionId}`

Nhưng cách Backend lọc dữ liệu cho 2 vai trò khác nhau hoàn toàn:

```mermaid
sequenceDiagram
    actor Caller as Người gọi API (Customer hoặc Admin)
    participant Ctrl as TransactionQueryController
    participant Svc as TransactionQueryService
    participant AccFac as AccountFacade
    participant DB as MySQL (banking_transaction)

    Caller->>Ctrl: GET /api/v1/transactions/{id} (kèm Bearer JWT)
    Ctrl->>Svc: getTransaction(principal, transactionId)
    alt Vai trò là ADMIN
        Svc->>DB: Tìm giao dịch theo id
        DB-->>Svc: Trả về TransactionSummary (xem toàn hệ thống)
    else Vai trò là CUSTOMER
        Svc->>AccFac: Lấy danh sách accountId thuộc sở hữu của userId trong JWT
        AccFac-->>Svc: ownedAccountIds (ví dụ: [10, 11])
        Svc->>DB: Tìm giao dịch theo id
        Svc->>Svc: Kiểm tra sourceAccountId hoặc targetAccountId có nằm trong [10, 11] không?
        alt Thuộc sở hữu của khách
            Svc-->>Caller: 200 OK (TransactionSummary)
        else Không thuộc sở hữu (hoặc ID không tồn tại)
            Svc-->>Caller: 404 RESOURCE_NOT_FOUND (Chống dò ID - Anti-Enumeration)
        end
    end
```

### 2 điểm tinh tế trong code thật cần chú ý:
1. **Ổn định thứ tự phân trang (`Stable Sort`):** Mở [TransactionQueryController.java](../../backend/src/main/java/com/bap/bank/transaction/internal/web/TransactionQueryController.java) bạn sẽ thấy:
   ```java
   Sort.by(Sort.Direction.DESC, "createdAt", "id")
   ```
   **Vì sao không chỉ sort theo `createdAt`?** Vì trong máy tính, 2 giao dịch có thể xảy ra trùng cùng 1 microsecond. Nếu chỉ sort theo `createdAt`, khi bấm sang Trang 2, MySQL có thể đổi chỗ dòng cũ và làm một giao dịch bị lặp lại hoặc biến mất! Thêm khóa phụ `"id"` đảm bảo thứ tự phân trang luôn cố định 100%.
2. **Chống lộ ID khi lọc theo `accountId`:** Nếu Khách A gửi `GET /api/v1/transactions?accountId=99` *(với #99 là tài khoản của Khách B)*, [TransactionQueryService.java](../../backend/src/main/java/com/bap/bank/transaction/internal/application/TransactionQueryService.java) kiểm tra `#99` không thuộc danh sách tài khoản của A → trả trang rỗng hoặc `404` tùy endpoint, tuyệt đối không trả giao dịch của Khách B.

---

## 3. Sơ đồ Quy trình 2: Xem Sổ cái kép (Ledger) & Chạy Đối soát Thời gian thực

Trên **Backoffice Portal → Tab "Sổ cái kép (Ledger)"**, Admin làm 2 việc cốt lõi của Phòng Kế toán:

```mermaid
flowchart TD
    ADM["Admin mở Tab Sổ cái kép trên Backoffice Portal"]
    REC_API["GET /api/v1/admin/ledger/reconciliation"]
    JRN_API["GET /api/v1/admin/ledger/journals"]
    DET_API["GET /api/v1/admin/ledger/journals/{journalId}"]

    SNAP["Chạy trong Transaction READ-ONLY + REPEATABLE_READ\n(Chụp 1 ảnh dữ liệu nhất quán)"]
    CHK1["1. Tính tổng posting từng tài khoản khách\nso với balance_projection"]
    CHK2["2. Kiểm tra phương trình cân bằng:\nSIMULATED_CASH (ASSET) == Tổng số dư khách (LIABILITY)"]
    RES["Trả JSON: balanced=true/false,\nsimulatedCashBalance, totalCustomerBalances, discrepancies"]

    ADM --> REC_API
    ADM --> JRN_API
    JRN_API -- "Admin bấm Xem Postings" --> DET_API

    REC_API --> SNAP
    SNAP --> CHK1
    CHK1 --> CHK2
    CHK2 --> RES
```

**Đọc code thật:**
- [AdminLedgerController.java](../../backend/src/main/java/com/bap/bank/ledger/internal/web/AdminLedgerController.java): 3 endpoint chỉ đọc (`listJournals`, `getJournal`, `getReconciliation`), được khóa chặt bởi `SecurityConfig` (`hasRole("ADMIN")`).
- [LedgerQueryService.java](../../backend/src/main/java/com/bap/bank/ledger/internal/application/LedgerQueryService.java): Gọi thẳng `LedgerService.reconcileAllBalances()` để kiểm tra chéo `posting` (Source of Truth) với `balance_projection` ngay trong 1 ảnh chụp `REPEATABLE_READ`.
- [AdminAuditController.java](../../backend/src/main/java/com/bap/bank/audit/internal/web/AdminAuditController.java) & [AuditQueryService.java](../../backend/src/main/java/com/bap/bank/audit/internal/application/AuditQueryService.java): Lọc `audit_log` theo `action`, `outcome` (`SUCCESS`/`FAILURE`), `actorUserId`, khoảng thời gian `from`/`to`.

---

## 4. Giải phẫu Giao diện 2 Portal React (Sau khi hoàn tất Slice 4)

Toàn bộ giao diện đều dùng chung HTTP Client [client.ts](../../frontend/src/api/client.ts) (tự đính kèm JWT, giữ nguyên số tiền dạng **Decimal String**, chuyển giờ UTC sang `Asia/Ho_Chi_Minh`):

1. **Cổng Khách Hàng ([CustomerPortalShell.tsx](../../frontend/src/portals/customer/CustomerPortalShell.tsx)) — 4 Tabs:**
   - **Tab 1 – Tài khoản & Số dư:** Mở tài khoản VND mới, xem trạng thái `ACTIVE`/`FROZEN` và số dư đọc từ `balance_projection`.
   - **Tab 2 – Chuyển tiền nội bộ:** Chọn tài khoản nguồn, nhập số tài khoản đích `BAP...`, tự sinh UUIDv4 `Idempotency-Key` mỗi lần bấm Xác nhận.
   - **Tab 3 – Lịch sử giao dịch *(Mới ở Slice 4)*:** Lọc theo từng tài khoản sở hữu & loại giao dịch (`DEPOSIT`/`TRANSFER`/`REVERSAL`), tự nhận diện chiều **Tiền ra (`-`)** màu đỏ và **Tiền vào (`+`)** màu xanh lá.
   - **Tab 4 – Hồ sơ cá nhân:** Xem/sửa họ tên, SĐT mô phỏng.

2. **Cổng Quản Trị ([BackofficePortalShell.tsx](../../frontend/src/portals/backoffice/BackofficePortalShell.tsx)) — 5 Tabs:**
   - **Tab 1 – Quản lý Tài khoản & Nạp tiền:** Lọc tài khoản, thực hiện Nạp tiền mô phỏng (`DEBIT SIMULATED_CASH` / `CREDIT khách`) và Khóa/Mở khóa tài khoản kèm lý do Audit.
   - **Tab 2 – Danh sách Khách hàng:** Tìm kiếm khách hàng theo họ tên, phân trang.
   - **Tab 3 – Lịch sử Giao dịch *(Mới ở Slice 4)*:** Tra cứu mọi giao dịch toàn hệ thống theo loại hoặc Account ID.
   - **Tab 4 – Sổ cái kép (Ledger) *(Mới ở Slice 4)*:** Thẻ **Đối soát Sổ cái** hiển thị trực tiếp số dư `SIMULATED_CASH` vs Tổng tiền gửi khách hàng + nút **"Chạy đối soát lại"** + bảng danh sách `Journals` + Dialog **"Xem Postings"** soi từng cặp `DEBIT` / `CREDIT`.
   - **Tab 5 – Nhật ký Kiểm toán (Audit) *(Mới ở Slice 4)*:** Lọc theo mã hành động (ví dụ `DEPOSIT_COMPLETED`, `TRANSFER_COMPLETED`, `LOGIN_FAILED`, `ACCESS_DENIED_403`, `ACCOUNT_FROZEN`) và kết quả `SUCCESS`/`FAILURE`.

---

## 5. Hướng dẫn Thực hành Test bằng Postman Collection

Dự án đã đóng gói sẵn bộ test API tại [postman/BAP-Bank-Release1.postman_collection.json](../../postman/BAP-Bank-Release1.postman_collection.json).
Cách dùng:
1. Bật Backend (`localhost:8080`) trong IntelliJ IDEA.
2. Mở ứng dụng **Postman** → bấm **Import** → chọn file `D:\BAP\postman\BAP-Bank-Release1.postman_collection.json`.
3. Chạy lần lượt từ thư mục **0 → 1 → 2 → 3 → 4**:
   - Request Login tự chạy script lưu `customerTokenA`, `customerTokenB`, `adminToken` vào biến Collection.
   - Request Mở tài khoản tự lưu `accountIdA`, `accountNumberA`, `accountNumberB`.
   - Request Nạp tiền & Chuyển tiền tự sinh `Idempotency-Key: {{$guid}}` chuẩn UUIDv4.
   - **Mẹo test chống bấm đúp trên Postman:** Ở request Chuyển tiền, hãy thử thay `{{$guid}}` bằng một chuỗi cố định (ví dụ `"11111111-1111-4111-8111-111111111111"`) rồi bấm **Send** 2 lần liên tiếp → lần 2 vẫn trả `201` với đúng `transactionId` cũ mà **không trừ tiền lần 2**! Sau đó giữ nguyên key đó nhưng đổi `amount` thành `"130000"` rồi bấm Send → Backend lập tức trả **`409 IDEMPOTENCY_KEY_CONFLICT`**!

---

## 6. 3 Câu hỏi Bảo vệ Đồ án / Phỏng vấn chốt Release 1

1. **Hỏi: Vì sao API tra cứu lịch sử giao dịch (`GET /api/v1/transactions`) của bạn phải giới hạn `Math.min(size, 100)` và sort theo `(createdAt DESC, id DESC)`?**
   - **Trả lời:** Giới hạn `size <= 100` để ngăn client gửi `size=1000000` gây tràn RAM/quá tải DB (chống DoS tầng ứng dụng). Sort thêm cột `id DESC` làm khóa phá hòa (*tie-breaker*) để khi nhiều giao dịch xảy ra trùng microsecond, phân trang không bị nhảy dòng hoặc lặp bản ghi giữa các trang.

2. **Hỏi: Tại sao màn hình Backoffice lại tách tab "Lịch sử Giao dịch" riêng với tab "Sổ cái kép (Ledger)"?**
   - **Trả lời:** `banking_transaction` lưu **ý định và ngữ cảnh nghiệp vụ** (khách nào chuyển cho khách nào, mã tham chiếu, ai khởi tạo, trạng thái), còn `journal` & `posting` lưu **sự thật kế toán bất biến** (các định khoản Nợ/Có cân bằng tuyệt đối dùng để đối soát số dư). Một giao dịch nghiệp vụ tương ứng 1 chứng từ sổ cái có ít nhất 2 dòng hạch toán đối ứng; tách 2 góc nhìn này chính là nguyên lý **Separation of Concerns** và **Data Ownership** của BAP.

3. **Hỏi: Bộ test tự động của bạn ở Release 1 đã kiểm chứng những rủi ro tài chính nào?**
   - **Trả lời:** Toàn bộ **36 test tự động** (`6` Unit/Architecture Tests bằng **Spring Modulith + ArchUnit** và `30` Integration Tests chạy trên **MySQL Test DB độc lập `bap_test`**) đã kiểm chứng: biên giới 6 module đóng, không phụ thuộc vòng, cấm `float`/`double`, tính bất biến 3 lớp của sổ cái, lưu UTC / hiển thị giờ Việt Nam, chống IDOR `404`/`403`, chống bấm đúp song song `Idempotency-Key`, 10 luồng tranh chấp số dư không âm tiền, 6 luồng chuyển chéo `A ↔ B` không Deadlock, hoàn tác `Reversal` đúng quy tắc và Rollback sạch khi lỗi ghi Audit.
