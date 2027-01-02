package com.bap.bank.ledger;

import java.math.BigDecimal;

public record TransferPostingResult(Long journalId, BigDecimal sourceBalanceAfter, BigDecimal targetBalanceAfter) {
}
