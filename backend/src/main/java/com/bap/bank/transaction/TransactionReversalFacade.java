package com.bap.bank.transaction;

import com.bap.bank.identity.AuthenticatedPrincipal;

/** Cho phép quản trị viên hoàn tác toàn bộ một giao dịch tài chính đã ghi sổ. */
public interface TransactionReversalFacade {

    ReversalResponse reverseTransaction(AuthenticatedPrincipal admin, String requestIp, Long originalTransactionId,
            String reason, String idempotencyKey);
}
