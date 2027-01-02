package com.bap.bank.transaction.internal.application;

import java.math.BigDecimal;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("bap.transaction.limits")
public record TransactionLimitsProperties(BigDecimal minAmountVnd, BigDecimal maxAmountVnd) {
}
