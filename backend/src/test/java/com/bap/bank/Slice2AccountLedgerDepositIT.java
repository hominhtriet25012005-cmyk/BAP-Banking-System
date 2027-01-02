package com.bap.bank;

import static org.assertj.core.api.Assertions.assertThat;

import com.bap.bank.ledger.LedgerFacade;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.TextNode;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

@ActiveProfiles("test")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class Slice2AccountLedgerDepositIT {

    private static final String REGISTER = "/api/v1/auth/register";
    private static final String LOGIN = "/api/v1/auth/login";
    private static final String ACCOUNTS = "/api/v1/accounts";
    private static final String ADMIN_ACCOUNTS = "/api/v1/admin/accounts";
    private static final String DEPOSITS = "/api/v1/admin/transactions/deposits";
    private static final String PASSWORD = "CustomerFixture-2027!";
    private static final String DEPOSIT_AMOUNT = "150000";

    private final HttpClient client = HttpClient.newHttpClient();

    @LocalServerPort
    private int port;

    @Autowired
    private ObjectMapper mapper;

    @Autowired
    private Environment environment;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private LedgerFacade ledger;

    @BeforeAll
    static void verifiesMySqlTestDatabase(@Autowired JdbcTemplate jdbc) {
        assertThat(jdbc.queryForObject("SELECT DATABASE()", String.class)).isEqualTo("bap_test");
        assertThat(jdbc.queryForObject("SELECT VERSION()", String.class)).matches("9\\.2\\.0(?:[-+].*)?");
    }

    @Test
    void customerOpensListsAndReadsTheirOwnAccount() throws Exception {
        String owner = registerCustomer();
        JsonNode opened = openAccount(owner);
        long accountId = opened.path("accountId").asLong();
        assertThat(accountId).isPositive();
        assertThat(opened.path("currency").asText()).isEqualTo("VND");
        assertThat(opened.path("balance")).isEqualTo(TextNode.valueOf("0"));
        assertThat(opened.path("status").asText()).isEqualTo("ACTIVE");

        JsonNode list = expectJson(request("GET", ACCOUNTS, null, owner, null), 200);
        assertThat(list.isArray()).isTrue();
        assertThat(list.size()).isEqualTo(1);
        assertThat(list.get(0).path("accountId").asLong()).isEqualTo(accountId);

        JsonNode detail = expectJson(request("GET", ACCOUNTS + "/" + accountId, null, owner, null), 200);
        assertThat(detail).isEqualTo(list.get(0));

        String anotherCustomer = registerCustomer();
        assertProblem(request("GET", ACCOUNTS + "/" + accountId, null, anotherCustomer, null),
                404, "RESOURCE_NOT_FOUND");
    }

    @Test
    void customerCannotDepositOrChangeAccountStatus() throws Exception {
        String customer = registerCustomer();
        long accountId = openAccount(customer).path("accountId").asLong();

        assertProblem(deposit(customer, accountId, DEPOSIT_AMOUNT, newKey()), 403, "ACCESS_DENIED");
        assertProblem(updateStatus(customer, accountId, "FROZEN"), 403, "ACCESS_DENIED");
    }

    @Test
    void adminDepositPersistsBalancedPostingsProjectionAndAudit() throws Exception {
        long accountId = openAccount(registerCustomer()).path("accountId").asLong();
        String admin = loginAdmin();

        JsonNode receipt = expectJson(deposit(admin, accountId, DEPOSIT_AMOUNT, newKey()), 201);
        assertThat(receipt.path("targetBalanceAfter")).isEqualTo(TextNode.valueOf(DEPOSIT_AMOUNT));
        long transactionId = receipt.path("transactionId").asLong();
        assertThat(transactionId).isPositive();

        var postings = jdbc.query("""
                SELECT p.side, a.code, p.amount
                FROM posting p
                JOIN journal j ON j.id = p.journal_id
                JOIN ledger_account a ON a.id = p.ledger_account_id
                WHERE j.business_tx_id = ? AND j.journal_type = 'DEPOSIT'
                ORDER BY p.line_no
                """, (row, index) -> new Posting(row.getString("side"), row.getString("code"),
                        row.getBigDecimal("amount")), transactionId);
        BigDecimal amount = new BigDecimal(DEPOSIT_AMOUNT);
        assertThat(postings).containsExactly(
                new Posting("DEBIT", "SIMULATED_CASH", amount),
                new Posting("CREDIT", "CUST_ACC_" + accountId, amount));
        assertThat(projectedBalance(accountId)).isEqualByComparingTo(amount);
        assertAudit("DEPOSIT_COMPLETED", "TRANSACTION", transactionId);

        var reconciliation = ledger.reconcileAllBalances();
        assertThat(reconciliation.balanced()).as("Sai lệch đối soát: %s", reconciliation.discrepancies()).isTrue();
    }

    @Test
    void concurrentDuplicateDepositsPostOnceAndReplayIdenticalResponses() throws Exception {
        long accountId = openAccount(registerCustomer()).path("accountId").asLong();
        String admin = loginAdmin();
        String key = newKey();
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        Callable<HttpResponse<String>> call = () -> {
            ready.countDown();
            if (!start.await(10, TimeUnit.SECONDS)) {
                throw new TimeoutException("The concurrent HTTP requests did not start.");
            }
            return deposit(admin, accountId, DEPOSIT_AMOUNT, key);
        };

        // Chờ cả hai luồng sẵn sàng rồi mới gửi yêu cầu với cùng khóa và nội dung.
        var executor = Executors.newFixedThreadPool(2);
        try {
            var first = executor.submit(call);
            var second = executor.submit(call);
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();

            JsonNode firstReceipt = expectJson(first.get(20, TimeUnit.SECONDS), 201);
            JsonNode secondReceipt = expectJson(second.get(20, TimeUnit.SECONDS), 201);
            assertThat(secondReceipt).isEqualTo(firstReceipt);
            assertThat(firstReceipt.path("targetBalanceAfter")).isEqualTo(TextNode.valueOf(DEPOSIT_AMOUNT));
        } finally {
            executor.shutdownNow();
        }

        assertProblem(deposit(admin, accountId, "160000", key), 409, "IDEMPOTENCY_KEY_CONFLICT");
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*)
                FROM journal j
                JOIN banking_transaction t ON t.id = j.business_tx_id
                WHERE t.target_account_id = ?
                """, Long.class, accountId)).isEqualTo(1L);
        assertThat(projectedBalance(accountId)).isEqualByComparingTo(DEPOSIT_AMOUNT);
    }

    @Test
    void frozenDepositReleasesTheKeyForReuseAfterUnfreezing() throws Exception {
        long accountId = openAccount(registerCustomer()).path("accountId").asLong();
        String admin = loginAdmin();
        String key = newKey();

        JsonNode frozen = expectJson(updateStatus(admin, accountId, "FROZEN"), 200);
        assertThat(frozen.path("status").asText()).isEqualTo("FROZEN");
        assertAudit("ACCOUNT_FROZEN", "ACCOUNT", accountId);

        assertProblem(deposit(admin, accountId, DEPOSIT_AMOUNT, key), 422, "ACCOUNT_FROZEN");
        assertThat(projectedBalance(accountId)).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM idempotency_record
                WHERE operation = 'DEPOSIT' AND idempotency_key = ?
                """, Long.class, key)).isZero();

        JsonNode active = expectJson(updateStatus(admin, accountId, "ACTIVE"), 200);
        assertThat(active.path("status").asText()).isEqualTo("ACTIVE");
        assertAudit("ACCOUNT_UNFROZEN", "ACCOUNT", accountId);

        JsonNode receipt = expectJson(deposit(admin, accountId, DEPOSIT_AMOUNT, key), 201);
        assertThat(receipt.path("targetBalanceAfter")).isEqualTo(TextNode.valueOf(DEPOSIT_AMOUNT));
    }

    @Test
    void rejectsNoncanonicalAmountsAndAmountsOutsideTransactionLimits() throws Exception {
        long accountId = openAccount(registerCustomer()).path("accountId").asLong();
        String admin = loginAdmin();

        assertProblem(deposit(admin, accountId, "100.50", newKey()), 400, "VALIDATION_ERROR");
        assertProblem(deposit(admin, accountId, "001000", newKey()), 400, "VALIDATION_ERROR");
        assertProblem(deposit(admin, accountId, "500", newKey()), 422, "LIMIT_EXCEEDED");
        assertProblem(deposit(admin, accountId, "60000000", newKey()), 422, "LIMIT_EXCEEDED");
    }

    private String registerCustomer() throws Exception {
        // Dùng khách hàng riêng cho từng lần chạy và giữ dữ liệu để các bút toán luôn có đủ số dư đối soát.
        String email = "slice2-" + UUID.randomUUID() + "@bap-test.invalid";
        expectJson(request("POST", REGISTER, Map.of("email", email, "password", PASSWORD,
                "fullName", "Slice Two Customer"), null, null), 201);
        return login(email, PASSWORD);
    }

    private String loginAdmin() throws Exception {
        return login(environment.getRequiredProperty("bap.security.default-admin.email"),
                environment.getRequiredProperty("bap.security.default-admin.password"));
    }

    private String login(String email, String password) throws Exception {
        JsonNode login = expectJson(request("POST", LOGIN, Map.of("email", email, "password", password),
                null, null), 200);
        String token = login.path("accessToken").asText();
        assertThat(token).isNotBlank();
        return token;
    }

    private JsonNode openAccount(String customer) throws Exception {
        return expectJson(request("POST", ACCOUNTS, null, customer, null), 201);
    }

    private HttpResponse<String> deposit(String token, long accountId, String amount, String key) throws Exception {
        return request("POST", DEPOSITS, Map.of("targetAccountId", accountId, "amount", amount,
                "description", "Slice Two Deposit"), token, key);
    }

    private HttpResponse<String> updateStatus(String token, long accountId, String status) throws Exception {
        return request("PATCH", ADMIN_ACCOUNTS + "/" + accountId + "/status",
                Map.of("status", status, "reason", "Slice Two Status Test"), token, null);
    }

    private BigDecimal projectedBalance(long accountId) {
        return jdbc.queryForObject("""
                SELECT bp.balance
                FROM balance_projection bp
                JOIN ledger_account a ON a.id = bp.ledger_account_id
                WHERE a.bank_account_id = ?
                """, BigDecimal.class, accountId);
    }

    private void assertAudit(String action, String targetType, long targetId) {
        assertThat(jdbc.query("""
                SELECT outcome FROM audit_log
                WHERE action = ? AND target_type = ? AND target_id = ?
                """, (row, index) -> row.getString("outcome"), action, targetType, Long.toString(targetId)))
                .containsExactly("SUCCESS");
    }

    private HttpResponse<String> request(String method, String path, Map<String, ?> body, String token, String key)
            throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                .timeout(Duration.ofSeconds(15));
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        if (key != null) {
            request.header("Idempotency-Key", key);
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

    private static String newKey() {
        return UUID.randomUUID().toString();
    }

    private record Posting(String side, String accountCode, BigDecimal amount) {
    }
}
