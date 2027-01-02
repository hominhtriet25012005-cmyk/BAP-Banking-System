package com.bap.bank.ledger.internal.application;

import java.util.List;

public record ReconciliationResponse(boolean balanced, String simulatedCashBalance, String totalCustomerBalances,
        List<String> discrepancies) {
}
