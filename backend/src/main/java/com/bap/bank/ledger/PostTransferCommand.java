package com.bap.bank.ledger;

import java.math.BigDecimal;

public record PostTransferCommand(Long businessTxId, Long sourceBankAccountId, Long targetBankAccountId,
        BigDecimal amount, String description) {
}
