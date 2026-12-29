# 02 – Bộ Nguyên lý Kiến trúc BAP (Banking Architecture Pattern)

> **Phiên bản:** DRAFT v0.1 (Phase 0 – Dự thảo phục vụ nghiên cứu, phản biện và phê duyệt)  
> **Cập nhật lần cuối:** 2026-12-29  
> **Trạng thái:** **OPEN** — Chưa phải đặc tả kiến trúc chốt cuối cùng; sẽ được tinh chỉnh sau khi hoàn tất nghiên cứu chuyên sâu ở Phase 1.

---

## 1. Định vị BAP

**BAP (Banking Architecture Pattern)** không phải một chuẩn kiến trúc hay Design Pattern chính thức của ngành công nghiệp phần mềm. BAP là khung phương pháp luận do dự án đề xuất nhằm tổ chức hệ thống phần mềm ngân hàng số bằng cách kết hợp:

- **Tư duy nghiệp vụ & quản trị ngân hàng thực tế** (phân tách nhiệm vụ, kiểm soát quyền hạn, sổ cái bất biến, khả năng kiểm toán và đối soát).
- **Các nền tảng kỹ thuật phần mềm đã được kiểm chứng:** Domain-Driven Design (DDD), Clean Architecture, Modular Monolith (`Spring Modulith`), SOLID, Dependency Injection và Event-Driven Architecture có chọn lọc.

**Nguyên tắc nền tảng:** Không ánh xạ cơ học *1 phòng ban ngân hàng = 1 module phần mềm*. Mọi ranh giới module phải xuất phát từ **Business Capability** và **Bounded Context**.

---

## 2. Tổng hợp Nguồn Nghiên cứu Tham chiếu

### 2.1. Vietcombank – Mô hình tổ chức và kiểm soát ngân hàng thương mại
Từ cấu trúc quản trị và điều hành của Vietcombank (Ngân hàng TMCP Ngoại thương Việt Nam — tuân thủ Luật Các tổ chức tín dụng và thông lệ quản trị rủi ro Basel):
- Bộ máy phân tách rõ giữa **Hội đồng quản trị**, **Ban Điều hành** (các khối chức năng: Khách hàng doanh nghiệp, Bán lẻ, Vốn & Tiền tệ, Vận hành & Công nghệ, Tài chính – Kế toán, Quản trị rủi ro, Pháp chế & Tuân thủ) và **Ban Kiểm soát / Kiểm tra nội bộ** hoạt động độc lập.
- **Bài học kiến trúc rút ra cho BAP:**
  - *Phân tách trách nhiệm & quyền lực* (tiền đề cho RBAC, Maker–Checker ở R2 và vai trò Auditor độc lập ở R3).
  - *Độc lập kế toán & kiểm toán:* Bộ phận ghi sổ (`Ledger`) và giám sát (`Audit`) không được phụ thuộc tùy tiện vào kênh giao dịch hay thao tác trực tiếp của nhân viên vận hành.
  - *Lý do không map 1:1 theo phòng ban:* Một phòng ban như Khối Bán lẻ sử dụng đồng thời nhiều năng lực phần mềm (`Customer`, `Account`, `Transaction`, `Savings`, `Loan`), nên phần mềm phải tổ chức theo **Business Capability** để tránh trùng lặp logic và phụ thuộc chéo.

### 2.2. Monzo Bank – Kiến trúc kỹ thuật ngân hàng số hiện đại
Từ các tài liệu kỹ thuật công khai của Monzo Bank (ngân hàng số xây dựng trên hàng nghìn microservices bằng Go và Apache Cassandra):
- **Core Financial Ledger bất biến (Append-Only Double-Entry):** Mọi biến động tiền tệ đều ghi nhận bằng bút toán kép bất biến; không sửa/xóa quá khứ, sai sót được điều chỉnh bằng bút toán bù trừ/hoàn tác; số dư có thể suy dẫn và kiểm chứng lại từ chuỗi bút toán.
- **Cô lập dữ liệu nghiêm ngặt (Strict Data Ownership):** Mỗi dịch vụ sở hữu không gian dữ liệu riêng (keyspace riêng trong Cassandra), tuyệt đối không cho phép dịch vụ khác đọc/ghi trực tiếp bảng nội bộ; mọi giao tiếp đi qua API rõ ràng để thu hẹp bán kính ảnh hưởng (*blast radius*).
- **Bài học vận dụng cho BAP:** Áp dụng trọn vẹn tư duy **Append-Only Ledger** và **Strict Data Ownership**, nhưng hiện thực hóa trong **Modular Monolith (`Spring Modulith` + MySQL InnoDB)** thay vì hàng nghìn Microservices để phù hợp với quy mô dự án cá nhân và đảm bảo tính toàn vẹn ACID trong một Local Transaction ở MVP.

### 2.3. BIAN Service Landscape – Chuẩn hóa miền năng lực ngân hàng
BIAN (*Banking Industry Architecture Network*) mô hình hóa hệ thống ngân hàng thành các **Service Domain** độc lập, không chồng lấn trách nhiệm và giao tiếp qua hợp đồng ngữ nghĩa (Semantic API). Đối chiếu 6 module Release 1 của BAP Bank với BIAN:

| Module BAP (Release 1) | Miền tham chiếu BIAN tương ứng | Trách nhiệm cốt lõi (Business Capability) |
|---|---|---|
| `Identity & Access` | *Session Dialogue / Access Control* (nền tảng bảo mật) | Xác thực danh tính, phát hành/kiểm tra JWT, vai trò & quyền truy cập. |
| `Customer` | *Party Reference Data Directory* | Hồ sơ khách hàng, thông tin định danh mô phỏng và liên kết chủ thể. |
| `Account` | *Current Account* (quản lý tài khoản thanh toán) | Mở tài khoản, vòng đời (`ACTIVE`/`FROZEN`), quyền sở hữu tài khoản. |
| `Transaction` | *Payment Execution* | Điều phối nghiệp vụ nạp/chuyển/hoàn tác, kiểm tra hạn mức, Idempotency và thứ tự khóa. |
| `Ledger` | *Financial Accounting / Position Keeping* | Sổ cái kép bất biến (`journal`, `posting`), tài khoản đối ứng, `Balance Projection` và đối soát. |
| `Audit` | *Compliance / Internal Audit Trail* | Ghi nhận dấu vết bất biến phục vụ truy vết giao dịch tài chính, bảo mật và thao tác quản trị. |

---

## 3. Dự thảo 10 Nguyên lý Kiến trúc BAP

Mỗi nguyên lý đều xác định rõ **Lý do**, **Lợi ích**, **Hạn chế/Đánh đổi** và **Cách kiểm chứng** trong BAP Bank.

### Nguyên lý 1: Responsibility Separation (Phân tách trách nhiệm)
- **Nội dung:** Tách biệt rạch ròi tầng giao diện/API, điều phối nghiệp vụ (Application), luật miền (Domain) và hạ tầng lưu trữ (Infrastructure); tách biệt vai trò vận hành, kế toán và kiểm toán.
- **Lợi ích:** Dễ đọc, dễ kiểm thử đơn vị, tránh dồn logic tài chính vào Controller hoặc JPA Entity.
- **Hạn chế:** Tăng số lượng lớp/DTO ban đầu; cần kỷ luật để không tạo abstraction dư thừa.
- **Kiểm chứng:** ArchUnit kiểm tra quy tắc phân lớp (`api` không gọi trực tiếp `repository`, Controller không trả JPA Entity).

### Nguyên lý 2: Business Capability (Tổ chức theo năng lực nghiệp vụ)
- **Nội dung:** Tổ chức mã nguồn theo `Package by Feature` tương ứng các năng lực nghiệp vụ (tham chiếu BIAN), không chia theo tầng kỹ thuật toàn cục và không chia cứng theo sơ đồ phòng ban.
- **Lợi ích:** Thay đổi một nghiệp vụ tập trung cục bộ trong 1 module; dễ giải thích và mở rộng từ 6 lên 12 module.
- **Hạn chế:** Đòi hỏi hiểu rõ nghiệp vụ ngân hàng trước khi cắt ranh giới; cắt sai sẽ sinh phụ thuộc vòng.
- **Kiểm chứng:** Rà soát đồ thị module (`Spring Modulith` documentation/PlantUML) và ADR-001.

### Nguyên lý 3: Module Boundary (Ranh giới module đóng)
- **Nội dung:** Mọi module mặc định là đóng (`internal` bị ẩn); cấm phụ thuộc vòng giữa các module và cấm Shared Kernel phình to hoặc đánh dấu `OPEN` để lách lỗi.
- **Lợi ích:** Ngăn hệ thống trượt thành "Big Ball of Mud" khi tăng quy mô qua 3 Release.
- **Hạn chế:** Bắt buộc phải thiết kế DTO/Public API rõ ràng khi gọi liên module.
- **Kiểm chứng:** `ApplicationModules.of(Application.class).verify()` (Spring Modulith) chạy tự động trong CI.

### Nguyên lý 4: Contract-Based Communication (Giao tiếp theo hợp đồng công khai)
- **Nội dung:** Giao tiếp nội bộ giữa các module đi qua Public Facade/Service Interface mang ngữ nghĩa nghiệp vụ (hoặc Domain Event cho tác vụ phụ sau commit); giao tiếp Backend–Frontend đi qua OpenAPI Contract sinh tự động.
- **Lợi ích:** Giảm coupling, kiểm soát breaking changes ở cả tầng Java lẫn TypeScript.
- **Hạn chế:** Cần duy trì quy trình sinh OpenAPI client và kiểm tra tương thích trước khi merge.
- **Kiểm chứng:** ArchUnit chặn gọi trực tiếp `internal` package; CI kiểm tra đồng bộ OpenAPI spec và TypeScript types.

### Nguyên lý 5: Data Ownership (Sở hữu dữ liệu độc lập)
- **Nội dung:** Mỗi module sở hữu hoàn toàn bảng dữ liệu, entity và repository của mình. Không có Foreign Key xuyên module trong MySQL; tham chiếu liên module kiểm tra qua Public Facade trong cùng transaction. Đặc biệt, `Ledger` sở hữu cả `journal`/`posting` lẫn `Balance Projection`.
- **Lợi ích:** Bảo toàn một đường ghi duy nhất (*Single Writer*), ngăn drift số dư và cho phép tách dịch vụ về sau nếu cần.
- **Hạn chế:** Không dùng được `JOIN` hoặc `CASCADE` xuyên module ở mức SQL; phải kiểm soát tính toàn vẹn tham chiếu bằng tầng ứng dụng và test.
- **Kiểm chứng:** ArchUnit chặn truy cập Repository ngoài module; kiểm tra Flyway migration không chứa FK xuyên module.

### Nguyên lý 6: Controlled Authority (Kiểm soát thẩm quyền chặt chẽ)
- **Nội dung:** Mọi hành động đều phải xác thực (JWT) và phân quyền ở Backend theo Role/Permission và quyền sở hữu tài nguyên (IDOR protection), bất kể UI đã ẩn chức năng. Tách rõ quyền `CUSTOMER` và `ADMIN` ở R1, mở rộng Maker–Checker ở R2.
- **Lợi ích:** Ngăn leo thang đặc quyền, ngăn truy cập/chuyển tiền trái phép từ tài khoản người khác.
- **Hạn chế:** Tăng số lượng test case phân quyền cho mọi endpoint.
- **Kiểm chứng:** Security Integration Tests kiểm tra đủ 401/403 (ví dụ Customer gọi API nạp tiền của Admin, hoặc Customer A chuyển tiền từ tài khoản Customer B).

### Nguyên lý 7: Process Integrity (Toàn vẹn quy trình tài chính)
- **Nội dung:** Giao dịch lõi (`Account`, `Transaction`, `Ledger`, `Audit` bắt buộc) thực thi đồng bộ trong một Local Database Transaction chuẩn ACID; khóa bi quan `Account → Ledger` theo `account_id` tăng dần; chống trùng lặp bằng `Idempotency-Key` và retry hữu hạn ngoài ranh giới TX đã lỗi.
- **Lợi ích:** Đảm bảo không âm số dư, không mất tiền, không trừ tiền hai lần khi có request song song hoặc deadlock.
- **Hạn chế:** Khóa bi quan làm giảm thông lượng đồng thời trên cùng một tài khoản nóng; cần giữ transaction thật ngắn.
- **Kiểm chứng:** Concurrent Integration Tests trên MySQL Test DB (duplicate key đồng thời, tranh chấp số dư, deadlock retry, rollback khi lỗi audit).

### Nguyên lý 8: Traceability (Khả năng truy vết & bất biến)
- **Nội dung:** Mọi biến động số dư đều phải có bút toán kép cân bằng (`∑Debit = ∑Credit`), bất biến (chỉ append, điều chỉnh bằng Reversal Entry), kèm Audit Log đồng bộ cho giao dịch tài chính và audit bảo mật cho thao tác nhạy cảm; mốc thời gian lưu nhất quán theo UTC.
- **Lợi ích:** Có thể tái tạo và đối soát chính xác số dư bất kỳ lúc nào; đáp ứng tư duy kiểm toán ngân hàng.
- **Hạn chế:** Dữ liệu sổ cái và audit chỉ tăng theo thời gian; cần chiến lược truy vấn phân trang/chỉ mục tốt.
- **Kiểm chứng:** Integration Test kiểm tra DB trigger/grants chặn `UPDATE`/`DELETE` trên bảng sổ cái, test Reversal, và test đối soát `SUM(postings) == Balance Projection`.

### Nguyên lý 9: Architecture Verification (Kiểm chứng kiến trúc tự động)
- **Nội dung:** Quy tắc kiến trúc không chỉ nằm trên giấy mà phải được mã hóa thành automated tests chạy trong mỗi lần build và CI.
- **Lợi ích:** Ngăn xói mòn kiến trúc (*architecture drift*) ngay cả khi phát triển nhanh với sự hỗ trợ của AI.
- **Hạn chế:** Cần đầu tư viết và bảo trì bộ test kiến trúc ngay từ lát cắt đầu tiên.
- **Kiểm chứng:** Spring Modulith Verification Test + ArchUnit Test Suite chạy bắt buộc trong Maven `verify` và GitHub Actions.

### Nguyên lý 10: Evolutionary Architecture (Kiến trúc tiến hóa có kiểm soát)
- **Nội dung:** Thiết kế đủ tốt cho Release hiện tại (không over-engineering, không tạo sẵn 12 module rỗng hay Microservices sớm), nhưng giữ ranh giới module, hợp đồng và sở hữu dữ liệu sạch để tiến hóa trơn tru từ Release 1 → Release 2 → Release 3.
- **Lợi ích:** Dự án cá nhân có thể bàn giao MVP chạy thật nhanh mà không mắc nợ kiến trúc khó gỡ.
- **Hạn chế:** Một số cơ chế (như EDA, Refresh Token, Maker–Checker, đa tiền tệ) sẽ đòi hỏi mở rộng có kỷ luật qua ADR khi chuyển Release.
- **Kiểm chứng:** Tuân thủ danh sách Definition of Done từng Release, ghi nhận mọi quyết định lớn bằng ADR và kiểm tra không có code/module chết.

---

## 4. Hạng mục cần bổ sung ở Phase 1 trước khi phê duyệt chính thức

- Bổ sung sơ đồ phụ thuộc trực quan (Mermaid) của 6 module Release 1 và đối chiếu chi tiết với ADR-001.
- Hoàn thiện danh sách quy tắc **ArchUnit** cụ thể ứng với từng nguyên lý (Nguyên lý 1, 3, 4, 5, 9).
- Trình Project Owner nghiệm thu để chuyển trạng thái tài liệu này từ `DRAFT v0.1` sang `APPROVED v1.0`.
