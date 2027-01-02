package com.bap.bank.ledger;

import java.math.BigDecimal;

public record PostDepositCommand(Long businessTxId, Long targetBankAccountId, BigDecimal amount, String description) {
}
