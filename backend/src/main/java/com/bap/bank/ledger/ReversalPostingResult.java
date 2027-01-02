package com.bap.bank.ledger;

import java.math.BigDecimal;

/** Số dư đích là null khi đảo giao dịch nạp tiền vì tài khoản tiền mô phỏng không có bản chiếu. */
public record ReversalPostingResult(Long reversalJournalId, Long originalJournalId, BigDecimal sourceBalanceAfter,
        BigDecimal targetBalanceAfter) {
}
