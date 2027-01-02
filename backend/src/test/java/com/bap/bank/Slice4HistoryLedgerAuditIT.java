package com.bap.bank;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.TextNode;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

@ActiveProfiles("test")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class Slice4HistoryLedgerAuditIT extends Slice3TransferTestSupport {

    private static final String TRANSACTIONS = "/api/v1/transactions";
    private static final String JOURNALS = "/api/v1/admin/ledger/journals";
    private static final String RECONCILIATION = "/api/v1/admin/ledger/reconciliation";
    private static final String AUDIT_LOGS = "/api/v1/admin/audit-logs";

    @Test
    void customerHistoryOnlyExposesOwnedTransactions() throws Exception {
        // Kiểm tra cả dữ liệu và tổng số giao dịch để lịch sử không làm lộ hoạt động của khách hàng khác.
        History history = createHistory();
        Session customer = history.accountA().owner();

        JsonNode page = expectJson(get(customer, TRANSACTIONS), 200);
        assertThat(page.path("totalElements").asLong()).isEqualTo(2);
        assertThat(items(page)).extracting(
                item -> item.path("transactionId").asLong(),
                item -> item.path("type").asText(),
                item -> item.path("amount"))
                .containsExactlyInAnyOrder(
                        tuple(history.depositAId(), "DEPOSIT", TextNode.valueOf("300000")),
                        tuple(transactionId(history.transferAB()), "TRANSFER", TextNode.valueOf("100000")));

        // Trả cùng mã lỗi cho tài khoản và giao dịch ngoài phạm vi để khách hàng không thể dò mã.
        assertProblem(get(customer, accountHistory(history.accountB())), 404, "RESOURCE_NOT_FOUND");
        assertProblem(get(customer, TRANSACTIONS + "/" + transactionId(history.transferBC())),
                404, "RESOURCE_NOT_FOUND");

        JsonNode detail = expectJson(get(customer, TRANSACTIONS + "/" + transactionId(history.transferAB())), 200);
        assertTransferDetail(detail, history.transferAB(), history.accountA(), history.accountB(), "100000");
    }

    @Test
    void adminHistoryFiltersByAccountAndType() throws Exception {
        // Kiểm tra bộ lọc tính cả giao dịch đến và đi, rồi loại tiền gửi khi chỉ chọn chuyển khoản.
        History history = createHistory();
        String accountPath = accountHistory(history.accountB());
        long transferABId = transactionId(history.transferAB());
        long transferBCId = transactionId(history.transferBC());

        JsonNode accountPage = expectJson(get(history.admin(), accountPath), 200);
        assertThat(accountPage.path("totalElements").asLong()).isEqualTo(3);
        assertThat(items(accountPage)).extracting(item -> item.path("transactionId").asLong())
                .containsExactlyInAnyOrder(history.depositBId(), transferABId, transferBCId);

        JsonNode transferPage = expectJson(get(history.admin(), accountPath + "&type=TRANSFER"), 200);
        assertThat(transferPage.path("totalElements").asLong()).isEqualTo(2);
        assertThat(items(transferPage)).extracting(
                item -> item.path("transactionId").asLong(),
                item -> item.path("type").asText())
                .containsExactlyInAnyOrder(tuple(transferABId, "TRANSFER"), tuple(transferBCId, "TRANSFER"));

        JsonNode detail = expectJson(get(history.admin(), TRANSACTIONS + "/" + transferBCId), 200);
        assertTransferDetail(detail, history.transferBC(), history.accountB(), history.accountC(), "50000");
    }

    @Test
    void adminCanViewBalancedLedgerAndCustomerIsDenied() throws Exception {
        // Kiểm tra chứng từ chuyển khoản khớp giao dịch và ghi Nợ, Có đúng tài khoản với cùng số tiền.
        History history = createHistory();
        long transferId = transactionId(history.transferAB());

        JsonNode journals = expectJson(get(history.admin(), JOURNALS + "?type=TRANSFER"), 200);
        List<JsonNode> journalItems = items(journals);
        assertThat(journalItems).allSatisfy(journal ->
                assertThat(journal.path("journalType").asText()).isEqualTo("TRANSFER"));
        List<JsonNode> matchingJournals = journalItems.stream()
                .filter(journal -> journal.path("businessTxId").asLong() == transferId)
                .toList();
        assertThat(matchingJournals).hasSize(1);
        long journalId = matchingJournals.getFirst().path("journalId").asLong();
        assertThat(journalId).isPositive();

        JsonNode detail = expectJson(get(history.admin(), JOURNALS + "/" + journalId), 200);
        assertThat(detail.path("journalId").asLong()).isEqualTo(journalId);
        assertThat(detail.path("businessTxId").asLong()).isEqualTo(transferId);
        assertThat(detail.path("journalType").asText()).isEqualTo("TRANSFER");
        JsonNode postings = detail.path("postings");
        assertThat(postings.isArray()).isTrue();
        List<JsonNode> lines = new ArrayList<>();
        postings.forEach(lines::add);
        assertThat(lines).extracting(
                line -> line.path("side").asText(),
                line -> line.path("ledgerAccountCode").asText(),
                line -> line.path("amount"))
                .containsExactlyInAnyOrder(
                        tuple("DEBIT", history.accountA().ledgerCode(), TextNode.valueOf("100000")),
                        tuple("CREDIT", history.accountB().ledgerCode(), TextNode.valueOf("100000")));

        // Kiểm tra tổng tiền mô phỏng khớp tổng số dư và chỉ quản trị viên được xem sổ cái.
        JsonNode reconciliation = expectJson(get(history.admin(), RECONCILIATION), 200);
        assertThat(reconciliation.path("balanced").booleanValue()).isTrue();
        JsonNode simulatedCash = reconciliation.path("simulatedCashBalance");
        JsonNode customerBalances = reconciliation.path("totalCustomerBalances");
        assertThat(simulatedCash.isTextual()).isTrue();
        assertThat(customerBalances.isTextual()).isTrue();
        assertThat(simulatedCash).isEqualTo(customerBalances);

        Session customer = history.accountA().owner();
        assertProblem(get(customer, JOURNALS), 403, "ACCESS_DENIED");
        assertProblem(get(customer, RECONCILIATION), 403, "ACCESS_DENIED");
    }

    @Test
    void adminCanFilterAuditLogsAndCustomerDenialIsPersisted() throws Exception {
        // Kiểm tra yêu cầu bị chặn vẫn được lưu để quản trị viên có thể truy vết theo người thực hiện.
        History history = createHistory();
        Session customer = history.accountA().owner();
        long customerUserId = customer.principal().userId();

        assertProblem(get(customer, AUDIT_LOGS), 403, "ACCESS_DENIED");
        assertThat(count("""
                SELECT COUNT(*) FROM audit_log
                WHERE actor_user_id = ? AND action = 'ACCESS_DENIED_403' AND outcome = 'DENIED'
                """, customerUserId)).isEqualTo(1);

        // Đối chiếu nhật ký thành công với cả hai giao dịch để kiểm tra dữ liệu truy vết do API trả về.
        JsonNode successes = expectJson(
                get(history.admin(), AUDIT_LOGS + "?action=TRANSFER_COMPLETED&outcome=SUCCESS"), 200);
        List<JsonNode> successItems = items(successes);
        assertThat(successItems).allSatisfy(event -> {
            assertThat(event.path("action").asText()).isEqualTo("TRANSFER_COMPLETED");
            assertThat(event.path("outcome").asText()).isEqualTo("SUCCESS");
        });
        assertTransferAudit(successItems, history.transferAB(), history.accountA(), history.accountB(), "100000");
        assertTransferAudit(successItems, history.transferBC(), history.accountB(), history.accountC(), "50000");

        JsonNode denials = expectJson(get(history.admin(), AUDIT_LOGS
                + "?action=ACCESS_DENIED_403&outcome=DENIED&actorUserId=" + customerUserId), 200);
        assertThat(denials.path("totalElements").asLong()).isEqualTo(1);
        assertThat(items(denials)).singleElement().satisfies(event -> {
            assertThat(event.path("action").asText()).isEqualTo("ACCESS_DENIED_403");
            assertThat(event.path("outcome").asText()).isEqualTo("DENIED");
            assertThat(event.path("actorUserId").asLong()).isEqualTo(customerUserId);
            assertThat(event.path("actorRole").asText()).isEqualTo("CUSTOMER");
        });
    }

    private History createHistory() throws Exception {
        // Tạo ba tài khoản mới cho mỗi ca để lịch sử tài khoản không phụ thuộc dữ liệu của lần chạy trước.
        Session admin = loginAdmin();
        Account accountA = openCustomerAccount();
        Account accountB = openCustomerAccount();
        Account accountC = openCustomerAccount();
        long depositAId = transactionId(deposit(admin, accountA, "300000"));
        long depositBId = transactionId(deposit(admin, accountB, "200000"));
        JsonNode transferAB = expectJson(transfer(accountA, accountB, "100000", newKey()), 201);
        JsonNode transferBC = expectJson(transfer(accountB, accountC, "50000", newKey()), 201);
        return new History(admin, accountA, accountB, accountC, depositAId, depositBId, transferAB, transferBC);
    }

    private static void assertTransferDetail(JsonNode detail, JsonNode receipt, Account source, Account target,
            String amount) {
        assertThat(detail.path("transactionId").asLong()).isEqualTo(transactionId(receipt));
        assertThat(detail.path("referenceCode").asText()).isNotBlank().isEqualTo(receipt.path("referenceCode").asText());
        assertThat(detail.path("type").asText()).isEqualTo("TRANSFER");
        assertThat(detail.path("sourceAccountId").asLong()).isEqualTo(source.id());
        assertThat(detail.path("targetAccountId").asLong()).isEqualTo(target.id());
        assertThat(detail.path("amount")).isEqualTo(TextNode.valueOf(amount));
        assertThat(detail.path("currency").asText()).isEqualTo("VND");
        assertThat(detail.path("status").asText()).isEqualTo("COMPLETED");
        assertThat(detail.path("initiatedByUserId").asLong()).isEqualTo(source.owner().principal().userId());
        assertThat(detail.path("description").isNull()).isTrue();
        assertThat(detail.path("reversedTransactionId").isNull()).isTrue();
        assertThat(detail.path("createdAt").asText()).isNotBlank().isEqualTo(receipt.path("createdAt").asText());
    }

    private static void assertTransferAudit(List<JsonNode> events, JsonNode receipt, Account source, Account target,
            String amount) {
        String transferId = Long.toString(transactionId(receipt));
        assertThat(events.stream().filter(event -> transferId.equals(event.path("targetId").asText())).toList())
                .singleElement().satisfies(event -> {
                    assertThat(event.path("actorUserId").asLong()).isEqualTo(source.owner().principal().userId());
                    assertThat(event.path("targetType").asText()).isEqualTo("TRANSACTION");
                    JsonNode metadata = event.path("metadata");
                    assertThat(metadata.isObject()).isTrue();
                    assertThat(metadata.path("referenceCode")).isEqualTo(receipt.path("referenceCode"));
                    assertThat(metadata.path("sourceAccountId").asLong()).isEqualTo(source.id());
                    assertThat(metadata.path("targetAccountId").asLong()).isEqualTo(target.id());
                    assertThat(metadata.path("amount")).isEqualTo(TextNode.valueOf(amount));
                    assertThat(metadata.path("journalId").asLong()).isPositive();
                });
    }

    private HttpResponse<String> get(Session caller, String path) throws Exception {
        return request("GET", path, null, caller.token(), null);
    }

    private static String accountHistory(Account account) {
        return TRANSACTIONS + "?accountId=" + account.id();
    }

    private static List<JsonNode> items(JsonNode page) {
        JsonNode items = page.path("items");
        assertThat(items.isArray()).isTrue();
        List<JsonNode> result = new ArrayList<>();
        items.forEach(result::add);
        return result;
    }

    private record History(Session admin, Account accountA, Account accountB, Account accountC,
            long depositAId, long depositBId, JsonNode transferAB, JsonNode transferBC) {
    }
}
