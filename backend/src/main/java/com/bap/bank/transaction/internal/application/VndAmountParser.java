package com.bap.bank.transaction.internal.application;

import com.bap.bank.shared.error.BapDomainException;
import java.math.BigDecimal;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
public class VndAmountParser {

    private static final Pattern CANONICAL_AMOUNT = Pattern.compile("^[1-9][0-9]*$");

    private final TransactionLimitsProperties limits;

    public VndAmountParser(TransactionLimitsProperties limits) {
        this.limits = limits;
    }

    public BigDecimal parse(String amount) {
        // Kiểm tra chuỗi trước khi chuyển kiểu để loại số lẻ, số 0 đầu chuỗi và dạng số mũ.
        if (amount == null || !CANONICAL_AMOUNT.matcher(amount).matches()) {
            throw new BapDomainException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "Amount must be a canonical positive integer string.");
        }

        BigDecimal value = new BigDecimal(amount);
        if (value.compareTo(limits.minAmountVnd()) < 0 || value.compareTo(limits.maxAmountVnd()) > 0) {
            throw new BapDomainException(HttpStatus.UNPROCESSABLE_ENTITY, "LIMIT_EXCEEDED",
                    "Amount is outside the configured VND transaction limits.");
        }
        return value;
    }
}
