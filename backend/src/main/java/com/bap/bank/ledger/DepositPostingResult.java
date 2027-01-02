package com.bap.bank.ledger;

import java.math.BigDecimal;

public record DepositPostingResult(Long journalId, BigDecimal targetBalanceAfter) {
}
