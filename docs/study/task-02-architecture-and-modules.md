# Task 2 – Kiến trúc BAP & Tính chất Tổ chức Code (Slice 0)

> **Mục tiêu Task 2:** Hiểu rõ *tại sao* dự án BAP Bank lại chia thư mục, chia tầng code, chia 2 Database và viết test kiến trúc tự động như hiện tại — khác hoàn toàn cách code đồ án thông thường ở trường.

---

## 1. Tại sao ngân hàng không chia code kiểu "1 cục controller / service / repository"?

Ở các đồ án nhỏ (như Quản lý Thư viện), ta hay chia theo **Tầng kỹ thuật (Package by Layer)**:
```text
com.library
├── controller/   (15 file Controller nhét chung)
├── service/      (15 file Service gọi chéo nhau loạn xạ)
└── repository/   (Ai thích @Autowired Repository nào cũng được!)
```
**Hậu quả khi làm ngân hàng:** `TransactionService` có thể tiện tay gọi thẳng `AccountRepository.save(...)` để cộng trừ tiền mà quên ghi sổ cái `Ledger` hay quên ghi `Audit` → sinh ra lỗ hổng mất tiền cực nguy hiểm!

Trong **BAP Bank**, ta chia theo **Tính năng nghiệp vụ (`Package by Feature`)** kết hợp **Clean Architecture** bên trong từng module:

```mermaid
flowchart LR
    subgraph MOD["Bên trong 1 Module (Ví dụ: account/)"]
        PUB["Cửa công khai (Root package): AccountFacade + AccountSummary DTO"]
        subgraph INT["Vùng kín (internal/ - Cấm module khác chọc vào!)"]
            WEB["web/ (Controller nhận HTTP)"]
            APP["application/ (Service điều phối + @Transactional)"]
            DOM["domain/ (Entity + Luật nghiệp vụ cốt lõi)"]
            INF["infrastructure/ (JPA Repository nối MySQL)"]
        end
    end

    OTHER["Module khác (Ví dụ: transaction)"] --> PUB
    PUB --> APP
    WEB --> APP
    APP --> DOM
    APP --> INF
```

### Tính chất của từng tầng bên trong 1 module:
1. **Thư mục gốc của module (Public API):** Chỉ chứa `Facade` (interface), `DTO` (Java `record` bất biến) và `package-info.java` (khai báo module này chỉ được phép gọi những module nào).
2. **`internal/web/`:** Chỉ nhận HTTP request, kiểm tra định dạng cơ bản (`@Valid`), chuyển tiếp sang `application/` và trả về JSON DTO. **Cấm gọi trực tiếp Repository, cấm trả JPA Entity!**
3. **`internal/application/`:** "Bộ não điều phối" — giữ `@Transactional`, gọi các Facade của module khác theo đúng thứ tự.
4. **`internal/domain/`:** Chứa Entity và các hàm luật nghiệp vụ bất biến (ví dụ `JournalEntity.requireBalanced(...)` kiểm tra Tổng Nợ = Tổng Có).
5. **`internal/infrastructure/`:** Chứa Spring Data JPA Repository và cấu hình kỹ thuật (như `JwtConfig`, `SecurityConfig`).

---

## 2. "Cảnh sát kiến trúc tự động" — Spring Modulith & ArchUnit

Điểm cực hay của dự án BAP là luật kiến trúc **không nằm trên giấy**, mà được ép bằng code test chạy mỗi lần build ([BapArchitectureTest.java](../../backend/src/test/java/com/bap/bank/BapArchitectureTest.java)):

| Bài test tự động | Kiểm tra điều gì? | Chuyện gì xảy ra nếu lỡ vi phạm? |
|---|---|---|
| `verifiesModulithBoundaries` | Không có vòng lặp giữa 6 module; mọi phụ thuộc phải đúng danh sách `allowedDependencies` trong `package-info.java`. | Build báo ĐỎ ngay lập tức! |
| `restControllersDoNotAccessRepositories` | Cấm mọi `@RestController` gọi thẳng `*Repository`. | Build báo ĐỎ! |
| `domainAndMonetaryFieldsDoNotUseFloatingPoint` | Cấm dùng `float`/`double` cho mọi trường tiền tệ hoặc trong gói `domain`. | Build báo ĐỎ! |
| `modulesDoNotAccessAnotherModulesInternalPackages` | Cấm module này import bất kỳ class nào nằm trong `..internal..` của module khác. | Build báo ĐỎ! |

---

## 3. Sơ đồ Tổ chức Database & Bảo vệ Môi trường Kiểm thử

```mermaid
flowchart LR
    subgraph MYSQL["MySQL Community Server 9.2.0 (localhost:3306)"]
        DEV["Database bap_dev (Dùng khi bạn bấm Web)"]
        TEST["Database bap_test (Chỉ dành cho bài Test tự động)"]
    end

    MIG["User bap_migrator (Quyền tạo bảng + Trigger)"]
    APP["User bap_app (Quyền tối thiểu: Cấm UPDATE/DELETE sổ cái!)"]
    GUARD["TestDatabaseSafetyGuard (Chặn cứng nếu Test trỏ nhầm bap_dev!)"]

    MIG -- "Chạy Flyway V1..V4" --> DEV
    MIG -- "Chạy Flyway V1..V4" --> TEST
    APP -- "Spring Boot (profile local)" --> DEV
    GUARD -- "Xác nhận đúng bap_test + UTC" --> TEST
    APP -- "Integration Tests (mvnw verify)" --> TEST
```

### Đọc nhanh 3 file cốt lõi của Slice 0 để hiểu tính chất hạ tầng:
1. **[TestDatabaseSafetyGuard.java](../../backend/src/main/java/com/bap/bank/shared/config/TestDatabaseSafetyGuard.java):** Chạy **trước cả lúc Spring mở kết nối MySQL**. Nếu ai đó cấu hình nhầm test trỏ vào `bap_dev` hoặc quên 3 tham số giờ UTC → ném lỗi `IllegalStateException` dừng chương trình ngay lập tức!
2. **[GlobalExceptionHandler.java](../../backend/src/main/java/com/bap/bank/shared/error/GlobalExceptionHandler.java):** Hứng mọi lỗi nghiệp vụ (`BapDomainException`), lỗi validate (`400`), và lỗi bất ngờ (`500`) để gom về 1 chuẩn JSON duy nhất (**RFC 9457 Problem Details**) kèm `errorCode` và `timestamp` UTC, không bao giờ để lộ tên bảng hay stack trace ra ngoài.
3. **[MySqlTestDatabaseBaselineIT.java](../../backend/src/test/java/com/bap/bank/MySqlTestDatabaseBaselineIT.java):** Chứng minh 6 thứ trên MySQL 9.2 thật: khóa bảo vệ `bap_test`, Flyway `V1..V4` + `SIMULATED_CASH`, `bap_app` bị chặn lỗi `1142`, Trigger chặn lỗi `45000`, collation phân biệt hoa thường `utf8mb4_0900_bin`, và giờ `Instant` UTC không bị lệch kể cả khi JVM chạy giờ Việt Nam `Asia/Ho_Chi_Minh`.

---

👉 **Xong Task 2 rồi!** Tích `[x]` vào Task 2 trong [00-study-roadmap.md](./00-study-roadmap.md) và chuyển sang **[Task 3 – Quy trình An ninh Ngân hàng (Slice 1)](./task-03-auth-jwt-rbac-audit.md)** nhé!
