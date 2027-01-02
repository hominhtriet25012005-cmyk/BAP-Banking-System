package com.bap.bank;

import static org.assertj.core.api.Assertions.assertThat;

import com.bap.bank.shared.config.TestDatabaseSafetyGuard;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;

// Yêu cầu HTTP thật xác nhận giao dịch trên luồng máy chủ để truy vấn JDBC thấy dữ liệu đã lưu.
/** Kiểm tra đăng ký, đăng nhập, hồ sơ và nhật ký bảo mật qua HTTP thật. */
@ActiveProfiles("test")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class Slice1AuthAndCustomerIT {

    private static final String REGISTER = "/api/v1/auth/register";
    private static final String LOGIN = "/api/v1/auth/login";
    private static final String AUTH_ME = "/api/v1/auth/me";
    private static final String CUSTOMER_ME = "/api/v1/customers/me";
    private static final String ADMIN_CUSTOMERS = "/api/v1/admin/customers";
    private static final String PASSWORD = "CustomerFixture-2027!";

    // Dùng danh tính riêng cho mỗi lần chạy để phân biệt dữ liệu kiểm thử và bản ghi nhật ký được giữ lại.
    private final String fixtureId = UUID.randomUUID().toString();
    private final String email = "slice1-" + fixtureId + "@bap-test.invalid";
    private final String fullName = "Slice One " + fixtureId;
    private final HttpClient client = HttpClient.newHttpClient();
    private boolean registrationAttempted;

    @LocalServerPort
    private int port;

    @Autowired
    private ObjectMapper mapper;

    @Autowired
    private JwtDecoder jwtDecoder;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private Environment environment;

    @AfterEach
    void deleteCustomerFixture() throws SQLException {
        if (!registrationAttempted) {
            return;
        }
        String url = environment.getRequiredProperty("spring.flyway.url");
        TestDatabaseSafetyGuard.validateUrl(url);

        // Dùng kết nối chạy migration đã qua kiểm tra an toàn để chỉ xóa hai bản ghi được phép thay đổi của ca kiểm thử.
        try (var connection = DriverManager.getConnection(url, environment.getRequiredProperty("spring.flyway.user"),
                environment.getRequiredProperty("spring.flyway.password"));
                var profile = connection.prepareStatement("""
                        DELETE FROM customer_profile
                        WHERE user_id IN (SELECT id FROM user_account WHERE email = ?)
                        """);
                var identity = connection.prepareStatement("DELETE FROM user_account WHERE email = ?")) {
            connection.setAutoCommit(false);
            try {
                profile.setString(1, email);
                profile.executeUpdate();
                identity.setString(1, email);
                identity.executeUpdate();
                connection.commit();
            } catch (SQLException exception) {
                connection.rollback();
                throw exception;
            }
        }
    }

    @Test
    void registersCustomerAndRejectsDuplicateAndInvalidRequests() throws Exception {
        // Đăng ký công khai phải tạo cả tài khoản lẫn hồ sơ và trả lỗi đúng định dạng cho ứng dụng khách.
        registerCustomer();
        assertProblem(request("POST", REGISTER, registrationBody(fullName), null), 409, "EMAIL_ALREADY_EXISTS");
        var invalid = request("POST", REGISTER, registrationBody(" "), null);
        assertProblem(invalid, 400, "VALIDATION_ERROR");
        assertThat(mapper.readTree(invalid.body()).path("errors").has("fullName")).isTrue();
    }

    @Test
    void issuesValidCustomerJwtAndReturnsCurrentIdentity() throws Exception {
        long userId = registerCustomer().path("userId").asLong();
        JsonNode login = loginAs(email, PASSWORD);
        String token = login.path("accessToken").asText();

        // Giải mã bằng bộ xác minh đã cấu hình để kiểm tra cả chữ ký và các trường JWT dùng khi chạy.
        var jwt = jwtDecoder.decode(token);
        assertThat(jwt.getHeaders()).containsEntry("alg", "HS256");
        assertThat(jwt.getClaimAsString("iss")).isEqualTo("bap-bank");
        assertThat(jwt.getAudience()).containsExactly("bap-api");
        assertThat(jwt.getSubject()).isEqualTo(Long.toString(userId));
        assertThat(jwt.getClaimAsStringList("roles")).containsExactly("ROLE_CUSTOMER");
        assertThat(jwt.getExpiresAt()).isAfter(Instant.now());

        JsonNode me = expectJson(request("GET", AUTH_ME, null, token), 200);
        assertThat(me.path("userId").asLong()).isEqualTo(userId);
        assertThat(me.path("email").asText()).isEqualTo(email);
        assertThat(me.path("role").asText()).isEqualTo("CUSTOMER");
    }

    @Test
    void failedLoginPersistsAuditWithoutPassword() throws Exception {
        long userId = registerCustomer().path("userId").asLong();
        String wrongPassword = "Wrong-" + fixtureId;
        assertThat(auditRows(userId, "LOGIN_FAILED")).isEmpty();

        assertProblem(request("POST", LOGIN, Map.of("email", email, "password", wrongPassword), null),
                401, "INVALID_CREDENTIALS");

        // Yêu cầu bị từ chối qua HTTP vẫn phải lưu sự kiện bảo mật cho danh tính này.
        assertThat(auditRows(userId, "LOGIN_FAILED")).singleElement().satisfies(row -> {
            assertThat(row.outcome()).isEqualTo("FAILURE");
            assertThat(row.metadata() == null ? "" : row.metadata()).doesNotContain(wrongPassword);
        });
    }

    @Test
    void customerReadsAndUpdatesTheirOwnProfile() throws Exception {
        JsonNode registration = registerCustomer();
        String token = loginAs(email, PASSWORD).path("accessToken").asText();
        JsonNode original = expectJson(request("GET", CUSTOMER_ME, null, token), 200);
        assertThat(original.path("customerId")).isEqualTo(registration.path("customerId"));
        assertThat(original.path("email").asText()).isEqualTo(email);
        assertThat(original.path("fullName").asText()).isEqualTo(fullName);

        // Đọc lại hồ sơ để xác nhận phản hồi PATCH khớp với dữ liệu đã lưu.
        String updatedName = "Updated " + fullName;
        String phone = "0900000123";
        JsonNode updated = expectJson(request("PATCH", CUSTOMER_ME,
                Map.of("fullName", updatedName, "phoneNumber", phone), token), 200);
        assertThat(updated.path("fullName").asText()).isEqualTo(updatedName);
        assertThat(updated.path("phoneNumber").asText()).isEqualTo(phone);
        JsonNode persisted = expectJson(request("GET", CUSTOMER_ME, null, token), 200);
        assertThat(persisted).isEqualTo(updated);
    }

    @Test
    void customerAdminRequestPersistsExactlyOneAccessDeniedAudit() throws Exception {
        long userId = registerCustomer().path("userId").asLong();
        String token = loginAs(email, PASSWORD).path("accessToken").asText();
        assertThat(auditRows(userId, "ACCESS_DENIED_403")).isEmpty();

        assertProblem(request("GET", ADMIN_CUSTOMERS, null, token), 403, "ACCESS_DENIED");

        // Đếm theo người thực hiện và hành động để bộ lọc kết quả không che mất sự kiện trùng.
        assertThat(auditRows(userId, "ACCESS_DENIED_403")).extracting(AuditRow::outcome).containsExactly("DENIED");
    }

    @Test
    void seededAdminListsCustomersWithPagination() throws Exception {
        JsonNode registration = registerCustomer();
        JsonNode login = loginAs(environment.getRequiredProperty("bap.security.default-admin.email"),
                environment.getRequiredProperty("bap.security.default-admin.password"));
        assertThat(login.path("user").path("role").asText()).isEqualTo("ADMIN");
        String token = login.path("accessToken").asText();

        // Tìm theo một phần tên của hồ sơ kiểm thử để khách hàng có sẵn không đẩy hồ sơ này khỏi trang đầu.
        String search = ADMIN_CUSTOMERS + "?query=" + fixtureId;
        JsonNode page = expectJson(request("GET", search, null, token), 200);
        assertThat(page.path("page").asInt(-1)).isZero();
        assertThat(page.path("size").asInt()).isEqualTo(20);
        assertThat(page.path("totalElements").asLong()).isEqualTo(1);
        assertThat(page.path("totalPages").asInt()).isEqualTo(1);
        JsonNode items = page.path("items");
        assertThat(items.isArray()).isTrue();
        assertThat(items.size()).isEqualTo(1);
        assertThat(items.get(0).path("customerId")).isEqualTo(registration.path("customerId"));
        assertThat(items.get(0).path("email").asText()).isEqualTo(email);

        JsonNode capped = expectJson(request("GET", search + "&page=1&size=101", null, token), 200);
        assertThat(capped.path("page").asInt()).isEqualTo(1);
        assertThat(capped.path("size").asInt()).isEqualTo(100);
        assertThat(capped.path("items").isEmpty()).isTrue();
    }

    @Test
    void authMeRequiresAuthentication() throws Exception {
        // Kiểm tra định dạng lỗi của bộ lọc bảo mật khi yêu cầu thiếu token Bearer.
        assertProblem(request("GET", AUTH_ME, null, null), 401, "UNAUTHORIZED");
    }

    private JsonNode registerCustomer() throws Exception {
        registrationAttempted = true;
        JsonNode registration = expectJson(request("POST", REGISTER, registrationBody(fullName), null), 201);
        assertThat(registration.path("userId").asLong()).isPositive();
        assertThat(registration.path("customerId").asLong()).isPositive();
        assertThat(registration.path("email").asText()).isEqualTo(email);
        assertThat(registration.path("fullName").asText()).isEqualTo(fullName);
        assertThat(registration.path("role").asText()).isEqualTo("CUSTOMER");
        return registration;
    }

    private Map<String, String> registrationBody(String name) {
        return Map.of("email", email, "password", PASSWORD, "fullName", name);
    }

    private JsonNode loginAs(String loginEmail, String password) throws Exception {
        return expectJson(request("POST", LOGIN, Map.of("email", loginEmail, "password", password), null), 200);
    }

    private List<AuditRow> auditRows(long userId, String action) {
        return jdbc.query("""
                SELECT outcome, metadata_json
                FROM audit_log
                WHERE actor_user_id = ? AND action = ?
                """, (row, index) -> new AuditRow(row.getString("outcome"), row.getString("metadata_json")),
                userId, action);
    }

    private HttpResponse<String> request(String method, String path, Map<String, String> body, String token)
            throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                .timeout(Duration.ofSeconds(15));
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        if (body == null) {
            request.method(method, HttpRequest.BodyPublishers.noBody());
        } else {
            request.header("Content-Type", "application/json")
                    .method(method, HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(body)));
        }
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private JsonNode expectJson(HttpResponse<String> response, int status) throws Exception {
        assertThat(response.statusCode()).as("%s %s", response.request().method(), response.uri().getPath())
                .isEqualTo(status);
        return mapper.readTree(response.body());
    }

    private void assertProblem(HttpResponse<String> response, int status, String code) throws Exception {
        assertThat(expectJson(response, status).path("errorCode").asText()).isEqualTo(code);
    }

    private record AuditRow(String outcome, String metadata) {
    }
}
