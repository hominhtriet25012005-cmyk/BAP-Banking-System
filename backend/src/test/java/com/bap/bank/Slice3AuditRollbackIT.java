package com.bap.bank;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;

import com.bap.bank.audit.AuditEventCommand;
import com.bap.bank.audit.AuditFacade;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.TextNode;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.util.AopTestUtils;

@ActiveProfiles("test")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class Slice3AuditRollbackIT extends Slice3TransferTestSupport {

    @MockitoSpyBean
    private AuditFacade auditFacade;

    @Test
    void auditFailureRollsBackTransferAndReleasesKeyForRetry() throws Exception {
        Account sender = openCustomerAccount();
        Account receiver = openCustomerAccount();
        deposit(loginAdmin(), sender, "300000");
        JsonNode senderBalanceBefore = accountBalance(sender);
        JsonNode receiverBalanceBefore = accountBalance(receiver);
        String key = newKey();

        // Gây lỗi tại bước kiểm toán bắt buộc sau khi nghiệp vụ đã tạo giao dịch và chứng từ.
        AuditFacade spy = AopTestUtils.getUltimateTargetObject(auditFacade);
        var event = ArgumentCaptor.forClass(AuditEventCommand.class);
        try {
            // Xóa lịch sử gọi của bước nạp tiền khởi tạo để chỉ kiểm tra đúng lệnh chuyển tiền bị lỗi kiểm toán.
            clearInvocations(spy);
            doThrow(new RuntimeException("Simulated audit failure")).doCallRealMethod()
                    .when(spy).recordInCurrentTransaction(any(AuditEventCommand.class));
            assertProblem(transfer(sender, receiver, "120000", key), 500, "INTERNAL_ERROR");
            verify(spy).recordInCurrentTransaction(event.capture());

            // Dùng mã kiểm toán nhận được để kiểm tra cả chứng từ hoặc bút toán còn sót sau khi hoàn tác.
            AuditEventCommand failedAudit = event.getValue();
            assertThat(failedAudit.action()).isEqualTo("TRANSFER_COMPLETED");
            long transactionId = Long.parseLong(failedAudit.targetId());
            long journalId = ((Number) failedAudit.metadata().get("journalId")).longValue();
            assertThat(accountBalance(sender)).isEqualTo(senderBalanceBefore);
            assertThat(accountBalance(receiver)).isEqualTo(receiverBalanceBefore);
            assertThat(count("SELECT COUNT(*) FROM banking_transaction WHERE id = ?", transactionId)).isZero();
            assertThat(count("SELECT COUNT(*) FROM journal WHERE business_tx_id = ?", transactionId)).isZero();
            assertThat(count("SELECT COUNT(*) FROM posting WHERE journal_id = ?", journalId)).isZero();
            assertTransferKeyReleased(sender, key);
            assertReconciled();
        } finally {
            reset(spy);
        }

        // Gửi lại cùng khóa sau khi khôi phục kiểm toán để xác nhận giao dịch có thể ghi sổ đúng một lần.
        JsonNode retry = expectJson(transfer(sender, receiver, "120000", key), 201);
        assertThat(retry.path("sourceBalanceAfter")).isEqualTo(TextNode.valueOf("180000"));
        assertThat(accountBalance(sender)).isEqualTo(TextNode.valueOf("180000"));
        assertThat(accountBalance(receiver)).isEqualTo(TextNode.valueOf("120000"));
        assertThat(count("""
                SELECT COUNT(*) FROM banking_transaction
                WHERE tx_type = 'TRANSFER' AND source_account_id = ? AND target_account_id = ?
                """, sender.id(), receiver.id())).isEqualTo(1);
        assertReconciled();
    }
}
