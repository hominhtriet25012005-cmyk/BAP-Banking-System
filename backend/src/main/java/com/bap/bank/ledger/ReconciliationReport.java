package com.bap.bank.ledger;

import java.math.BigDecimal;
import java.util.List;

public record ReconciliationReport(boolean balanced, BigDecimal simulatedCashBalance, BigDecimal totalCustomerBalances,
        List<String> discrepancies) {

    public ReconciliationReport {
        discrepancies = List.copyOf(discrepancies);
    }
}
