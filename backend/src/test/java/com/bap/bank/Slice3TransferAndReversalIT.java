package com.bap.bank;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.bap.bank.identity.AuthenticatedPrincipal;
import com.bap.bank.ledger.LedgerFacade;
import com.bap.bank.shared.error.BapDomainException;
import com.bap.bank.transaction.ReversalResponse;
import com.bap.bank.transaction.TransactionReversalFacade;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.TextNode;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.stream.IntStream;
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
class Slice3TransferAndReversalIT extends Slice3TransferTestSupport {

    @Autowired
    private TransactionReversalFacade reversals;

    @Test
    void transferPersistsBalancedPostingsAndAudit() throws Exception {
        // Đối chiếu phản hồi chuyển tiền với hai dòng Nợ, Có và số dư đã ghi sổ.
        Account sender = openCustomerAccount();
        Account receiver = openCustomerAccount();
        deposit(loginAdmin(), sender, "300000");

        JsonNode receipt = expectJson(transfer(sender, receiver, "120000", newKey()), 201);
        assertThat(receipt.path("targetAccountNumber").asText()).isEqualTo(receiver.number());
        assertThat(receipt.path("sourceBalanceAfter")).isEqualTo(TextNode.valueOf("180000"));
        assertThat(accountBalance(sender)).isEqualTo(TextNode.valueOf("180000"));
        assertThat(accountBalance(receiver)).isEqualTo(TextNode.valueOf("120000"));

        long transactionId = transactionId(receipt);
        assertPostings(transactionId, "TRANSFER", sender.ledgerCode(), receiver.ledgerCode(), "120000");
        assertSuccessfulAudit("TRANSFER_COMPLETED", transactionId);
        assertReconciled();
    }

    @Test
    void rejectsUnauthorizedOrInvalidTransfersAndReleasesFailedKeys() throws Exception {
        // Kiểm tra lỗi nghiệp vụ và xác nhận nhật ký từ chối vẫn được lưu sau khi giao dịch bị hoàn tác.
        Account sender = openCustomerAccount();
        Account receiver = openCustomerAccount();
        Session admin = loginAdmin();

        assertProblem(transfer(receiver.owner(), sender, receiver, "1000", newKey()), 403, "ACCESS_DENIED");
        assertThat(count("""
                SELECT COUNT(*) FROM audit_log
                WHERE actor_user_id = ? AND actor_role = 'CUSTOMER' AND action = 'ACCESS_DENIED_403'
                  AND target_type = 'ACCOUNT' AND target_id = ? AND outcome = 'DENIED'
                """, receiver.owner().principal().userId(), Long.toString(sender.id()))).isEqualTo(1);
        assertProblem(transfer(sender, sender, "1000", newKey()), 422, "SAME_ACCOUNT_TRANSFER");
        assertProblem(transfer(sender, receiver, "100.50", newKey()), 400, "VALIDATION_ERROR");
        assertProblem(transfer(sender, receiver, "001000", newKey()), 400, "VALIDATION_ERROR");
        assertProblem(transfer(sender, receiver, "500", newKey()), 422, "LIMIT_EXCEEDED");
        assertProblem(transfer(sender, receiver, "60000000", newKey()), 422, "LIMIT_EXCEEDED");

        // Gửi lại đúng yêu cầu sau khi xử lý nguyên nhân lỗi để kiểm tra khóa đã được giải phóng.
        String insufficientFundsKey = newKey();
        assertProblem(transfer(sender, receiver, "1000", insufficientFundsKey), 422, "INSUFFICIENT_FUNDS");
        assertTransferKeyReleased(sender, insufficientFundsKey);
        deposit(admin, sender, "10000");
        expectJson(transfer(sender, receiver, "1000", insufficientFundsKey), 201);

        for (Account frozen : List.of(receiver, sender)) {
            String frozenKey = newKey();
            updateStatus(admin, frozen, "FROZEN");
            assertProblem(transfer(sender, receiver, "1000", frozenKey), 422, "ACCOUNT_FROZEN");
            assertTransferKeyReleased(sender, frozenKey);
            updateStatus(admin, frozen, "ACTIVE");
            expectJson(transfer(sender, receiver, "1000", frozenKey), 201);
        }
        assertThat(accountBalance(sender)).isEqualTo(TextNode.valueOf("7000"));
        assertThat(accountBalance(receiver)).isEqualTo(TextNode.valueOf("3000"));
        assertReconciled();
    }

    @Test
    void concurrentDuplicateTransferPostsOnceAndReplaysSameSnapshot() throws Exception {
        // Hai yêu cầu trùng khóa và nội dung phải dùng chung kết quả đã lưu và chỉ ghi sổ một lần.
        Account sender = openCustomerAccount();
        Account receiver = openCustomerAccount();
        deposit(loginAdmin(), sender, "300000");
        String key = newKey();
        Callable<HttpResponse<String>> request = () -> transfer(sender, receiver, "120000", key);

        var responses = sendTogether(List.of(request, request));
        JsonNode firstReceipt = expectJson(responses.getFirst(), 201);
        assertThat(expectJson(responses.getLast(), 201)).isEqualTo(firstReceipt);
        assertThat(firstReceipt.path("sourceBalanceAfter")).isEqualTo(TextNode.valueOf("180000"));
        assertProblem(transfer(sender, receiver, "130000", key), 409, "IDEMPOTENCY_KEY_CONFLICT");
        assertThat(count("""
                SELECT COUNT(*) FROM journal j
                JOIN banking_transaction t ON t.id = j.business_tx_id
                WHERE j.journal_type = 'TRANSFER' AND t.source_account_id = ? AND t.target_account_id = ?
                """, sender.id(), receiver.id())).isEqualTo(1);
        assertThat(accountBalance(sender)).isEqualTo(TextNode.valueOf("180000"));
        assertThat(accountBalance(receiver)).isEqualTo(TextNode.valueOf("120000"));
        assertReconciled();
    }

    @Test
    void tenConcurrentTransfersCannotOverdrawTheSameAccount() throws Exception {
        // Mười yêu cầu cùng tranh một số dư chỉ đủ cho năm giao dịch, nên năm yêu cầu còn lại phải bị từ chối.
        Account sender = openCustomerAccount();
        Account receiver = openCustomerAccount();
        deposit(loginAdmin(), sender, "500000");
        var requests = IntStream.range(0, 10)
                .mapToObj(index -> transferRequest(sender, receiver, "100000", newKey()))
                .toList();

        var responses = sendTogether(requests);
        assertThat(responses).extracting(HttpResponse::statusCode)
                .containsExactlyInAnyOrder(201, 201, 201, 201, 201, 422, 422, 422, 422, 422);
        for (var response : responses) {
            if (response.statusCode() == 422) {
                assertProblem(response, 422, "INSUFFICIENT_FUNDS");
            }
        }
        assertThat(accountBalance(sender)).isEqualTo(TextNode.valueOf("0"));
        assertThat(accountBalance(receiver)).isEqualTo(TextNode.valueOf("500000"));
        assertReconciled();
    }

    @Test
    void concurrentCrossTransfersCompleteAndConserveTotalBalance() throws Exception {
        // Gửi đồng thời theo hai chiều để kiểm tra thứ tự khóa khi hai tài khoản đổi vai trò nguồn và đích.
        Account first = openCustomerAccount();
        Account second = openCustomerAccount();
        Session admin = loginAdmin();
        deposit(admin, first, "500000");
        deposit(admin, second, "500000");
        List<Callable<HttpResponse<String>>> requests = new ArrayList<>();
        for (int index = 0; index < 3; index++) {
            requests.add(transferRequest(first, second, "50000", newKey()));
            requests.add(transferRequest(second, first, "30000", newKey()));
        }

        for (var response : sendTogether(requests)) {
            expectJson(response, 201);
        }
        BigDecimal firstBalance = ledger.findBalanceByBankAccountId(first.id());
        BigDecimal secondBalance = ledger.findBalanceByBankAccountId(second.id());
        assertThat(firstBalance).isEqualByComparingTo("440000");
        assertThat(secondBalance).isEqualByComparingTo("560000");
        assertThat(firstBalance.add(secondBalance)).isEqualByComparingTo("1000000");
        assertReconciled();
    }

    @Test
    void reversesTransferAndDepositAndRejectsInvalidReversals() throws Exception {
        // Hoàn tác chuyển tiền phải đảo đúng hai bút toán và phục hồi số dư của cả hai tài khoản.
        Account sender = openCustomerAccount();
        Account receiver = openCustomerAccount();
        Session admin = loginAdmin();
        deposit(admin, sender, "300000");
        long originalTransferId = transactionId(expectJson(transfer(sender, receiver, "120000", newKey()), 201));

        ReversalResponse transferReversal = reverse(admin, originalTransferId);
        assertThat(transferReversal.reversedTransactionId()).isEqualTo(originalTransferId);
        assertThat(transferReversal.sourceBalanceAfter()).isEqualTo("0");
        assertThat(transferReversal.targetBalanceAfter()).isEqualTo("300000");
        assertThat(accountBalance(sender)).isEqualTo(TextNode.valueOf("300000"));
        assertThat(accountBalance(receiver)).isEqualTo(TextNode.valueOf("0"));
        assertPostings(transferReversal.transactionId(), "REVERSAL",
                receiver.ledgerCode(), sender.ledgerCode(), "120000");
        assertSuccessfulAudit("REVERSAL_COMPLETED", transferReversal.transactionId());
        assertReconciled();
        assertReversalProblem(admin, originalTransferId, 409, "ALREADY_REVERSED");

        // Kiểm tra tài khoản bị khóa khi vẫn đủ tiền, sau đó cho bên nhận chi hết tiền để thử lỗi thiếu số dư.
        long secondTransferId = transactionId(expectJson(transfer(sender, receiver, "120000", newKey()), 201));
        updateStatus(admin, sender, "FROZEN");
        assertReversalProblem(admin, secondTransferId, 422, "ACCOUNT_FROZEN");
        updateStatus(admin, sender, "ACTIVE");
        expectJson(transfer(receiver, sender, "120000", newKey()), 201);
        assertReversalProblem(admin, secondTransferId, 422, "INSUFFICIENT_FUNDS");
        assertThat(accountBalance(sender)).isEqualTo(TextNode.valueOf("300000"));
        assertThat(accountBalance(receiver)).isEqualTo(TextNode.valueOf("0"));
        assertThat(count("""
                SELECT COUNT(*) FROM banking_transaction WHERE reversed_transaction_id = ?
                """, secondTransferId)).isZero();

        // Hoàn tác nạp tiền phải ghi Có quỹ mô phỏng và trả tài khoản khách hàng về số dư ban đầu.
        Account depositor = openCustomerAccount();
        long originalDepositId = transactionId(deposit(admin, depositor, "200000"));
        ReversalResponse depositReversal = reverse(admin, originalDepositId);
        assertThat(depositReversal.reversedTransactionId()).isEqualTo(originalDepositId);
        assertThat(depositReversal.sourceBalanceAfter()).isEqualTo("0");
        assertThat(depositReversal.targetAccountId()).isNull();
        assertThat(depositReversal.targetBalanceAfter()).isNull();
        assertThat(accountBalance(depositor)).isEqualTo(TextNode.valueOf("0"));
        assertPostings(depositReversal.transactionId(), "REVERSAL",
                depositor.ledgerCode(), "SIMULATED_CASH", "200000");
        assertSuccessfulAudit("REVERSAL_COMPLETED", depositReversal.transactionId());
        assertReconciled();
    }

    private void updateStatus(Session admin, Account account, String status) throws Exception {
        JsonNode response = expectJson(request("PATCH", "/api/v1/admin/accounts/" + account.id() + "/status",
                Map.of("status", status, "reason", "Slice Three Status Test"), admin.token(), null), 200);
        assertThat(response.path("status").asText()).isEqualTo(status);
    }

    private void assertPostings(long transactionId, String journalType, String debitCode, String creditCode,
            String amount) {
        var postings = jdbc.query("""
                SELECT p.side, a.code, p.amount
                FROM posting p
                JOIN journal j ON j.id = p.journal_id
                JOIN ledger_account a ON a.id = p.ledger_account_id
                WHERE j.business_tx_id = ? AND j.journal_type = ?
                """, (row, index) -> new Posting(row.getString("side"), row.getString("code"),
                        row.getBigDecimal("amount")), transactionId, journalType);
        BigDecimal vnd = new BigDecimal(amount);
        assertThat(postings).containsExactlyInAnyOrder(
                new Posting("DEBIT", debitCode, vnd), new Posting("CREDIT", creditCode, vnd));
    }

    private void assertSuccessfulAudit(String action, long transactionId) {
        assertThat(jdbc.query("""
                SELECT outcome FROM audit_log
                WHERE action = ? AND target_type = 'TRANSACTION' AND target_id = ?
                """, (row, index) -> row.getString("outcome"), action, Long.toString(transactionId)))
                .containsExactly("SUCCESS");
    }

    private Callable<HttpResponse<String>> transferRequest(Account sender, Account receiver, String amount, String key) {
        return () -> transfer(sender, receiver, amount, key);
    }

    private static List<HttpResponse<String>> sendTogether(List<Callable<HttpResponse<String>>> requests)
            throws Exception {
        CountDownLatch ready = new CountDownLatch(requests.size());
        CountDownLatch start = new CountDownLatch(1);
        var executor = Executors.newFixedThreadPool(requests.size());
        try {
            List<Future<HttpResponse<String>>> futures = new ArrayList<>();
            for (var request : requests) {
                futures.add(executor.submit(() -> {
                    ready.countDown();
                    if (!start.await(10, TimeUnit.SECONDS)) {
                        throw new TimeoutException("Concurrent transfer requests were not released.");
                    }
                    return request.call();
                }));
            }
            assertThat(ready.await(5, TimeUnit.SECONDS)).as("Tất cả luồng đã sẵn sàng").isTrue();
            start.countDown();
            List<HttpResponse<String>> responses = new ArrayList<>();
            for (var future : futures) {
                responses.add(future.get(20, TimeUnit.SECONDS));
            }
            return responses;
        } finally {
            executor.shutdownNow();
        }
    }

    private ReversalResponse reverse(Session admin, long transactionId) {
        return reversals.reverseTransaction(admin.principal(), "127.0.0.1", transactionId,
                "Slice Three Reversal Test", newKey());
    }

    private void assertReversalProblem(Session admin, long transactionId, int status, String code) {
        assertThatExceptionOfType(BapDomainException.class).isThrownBy(() -> reverse(admin, transactionId))
                .satisfies(exception -> {
                    assertThat(exception.getStatus().value()).isEqualTo(status);
                    assertThat(exception.getErrorCode()).isEqualTo(code);
                });
    }

    private record Posting(String side, String accountCode, BigDecimal amount) {
    }
}

/** Chia sẻ thao tác chuẩn bị dữ liệu và gọi API giữa hai lớp kiểm thử. */
abstract class Slice3TransferTestSupport {

    private static final String REGISTER = "/api/v1/auth/register";
    private static final String LOGIN = "/api/v1/auth/login";
    private static final String ACCOUNTS = "/api/v1/accounts";
    private static final String DEPOSITS = "/api/v1/admin/transactions/deposits";
    private static final String TRANSFERS = "/api/v1/transactions/transfers";
    private static final String PASSWORD = "CustomerFixture-2027!";

    private final HttpClient client = HttpClient.newHttpClient();

    @LocalServerPort
    private int port;

    @Autowired
    private ObjectMapper mapper;

    @Autowired
    private Environment environment;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    LedgerFacade ledger;

    @BeforeAll
    static void verifiesMySqlTestDatabase(@Autowired JdbcTemplate jdbc) {
        assertThat(jdbc.queryForObject("SELECT DATABASE()", String.class)).isEqualTo("bap_test");
        assertThat(jdbc.queryForObject("SELECT VERSION()", String.class)).matches("9\\.2\\.0(?:[-+].*)?");
    }

    Account openCustomerAccount() throws Exception {
        // Tạo tài khoản riêng mỗi lần chạy và giữ nguyên dữ liệu đã ghi sổ để đối soát được toàn bộ lịch sử.
        String email = "slice3-" + UUID.randomUUID() + "@bap-test.invalid";
        expectJson(request("POST", REGISTER, Map.of("email", email, "password", PASSWORD,
                "fullName", "Slice Three Customer"), null, null), 201);
        Session owner = login(email, PASSWORD);
        JsonNode response = expectJson(request("POST", ACCOUNTS, null, owner.token(), null), 201);
        long id = response.path("accountId").asLong();
        String number = response.path("accountNumber").asText();
        assertThat(id).isPositive();
        assertThat(number).isNotBlank();
        return new Account(owner, id, number);
    }

    Session loginAdmin() throws Exception {
        return login(environment.getRequiredProperty("bap.security.default-admin.email"),
                environment.getRequiredProperty("bap.security.default-admin.password"));
    }

    private Session login(String email, String password) throws Exception {
        JsonNode response = expectJson(request("POST", LOGIN, Map.of("email", email, "password", password),
                null, null), 200);
        String token = response.path("accessToken").asText();
        JsonNode user = response.path("user");
        long userId = user.path("userId").asLong();
        assertThat(token).isNotBlank();
        assertThat(userId).isPositive();
        return new Session(token, new AuthenticatedPrincipal(userId, user.path("email").asText(),
                user.path("role").asText()));
    }

    JsonNode deposit(Session admin, Account target, String amount) throws Exception {
        return expectJson(request("POST", DEPOSITS, Map.of("targetAccountId", target.id(), "amount", amount),
                admin.token(), newKey()), 201);
    }

    HttpResponse<String> transfer(Account sender, Account receiver, String amount, String key) throws Exception {
        return transfer(sender.owner(), sender, receiver, amount, key);
    }

    HttpResponse<String> transfer(Session caller, Account sender, Account receiver, String amount, String key)
            throws Exception {
        return request("POST", TRANSFERS, Map.of("sourceAccountId", sender.id(),
                "targetAccountNumber", receiver.number(), "amount", amount), caller.token(), key);
    }

    JsonNode accountBalance(Account account) throws Exception {
        return expectJson(request("GET", ACCOUNTS + "/" + account.id(), null, account.owner().token(), null), 200)
                .path("balance");
    }

    void assertTransferKeyReleased(Account sender, String key) {
        assertThat(count("""
                SELECT COUNT(*) FROM idempotency_record
                WHERE principal_id = ? AND operation = 'TRANSFER' AND idempotency_key = ?
                """, sender.owner().principal().userId(), key)).isZero();
    }

    long count(String sql, Object... parameters) {
        return jdbc.queryForObject(sql, Long.class, parameters);
    }

    void assertReconciled() {
        var reconciliation = ledger.reconcileAllBalances();
        assertThat(reconciliation.balanced()).as("Sai lệch đối soát: %s", reconciliation.discrepancies()).isTrue();
    }

    HttpResponse<String> request(String method, String path, Map<String, ?> body, String token, String key)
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

    JsonNode expectJson(HttpResponse<String> response, int status) throws Exception {
        assertThat(response.statusCode()).as("%s %s: %s",
                response.request().method(), response.uri().getPath(), response.body()).isEqualTo(status);
        return mapper.readTree(response.body());
    }

    void assertProblem(HttpResponse<String> response, int status, String code) throws Exception {
        assertThat(expectJson(response, status).path("errorCode").asText()).isEqualTo(code);
    }

    static long transactionId(JsonNode receipt) {
        long id = receipt.path("transactionId").asLong();
        assertThat(id).isPositive();
        return id;
    }

    static String newKey() {
        return UUID.randomUUID().toString();
    }

    record Session(String token, AuthenticatedPrincipal principal) {
    }

    record Account(Session owner, long id, String number) {
        String ledgerCode() {
            return "CUST_ACC_" + id;
        }
    }
}
