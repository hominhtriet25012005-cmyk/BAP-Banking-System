package com.bap.bank.ledger;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.Map;

/** Cung cấp nghiệp vụ ghi sổ và đọc số dư qua hợp đồng độc lập với bảng sổ cái. */
public interface LedgerFacade {

    // Tham gia giao dịch mở tài khoản để tài khoản và số dư ban đầu được tạo cùng nhau.
    void provisionCustomerAccount(Long bankAccountId);

    BigDecimal findBalanceByBankAccountId(Long bankAccountId);

    // Đọc theo lô để bên gọi ghép số dư với danh sách tài khoản trong một lần truy vấn.
    Map<Long, BigDecimal> findBalancesByBankAccountIds(Collection<Long> bankAccountIds);

    // Ghi bút toán và cập nhật số dư trong giao dịch nghiệp vụ của bên gọi.
    DepositPostingResult postDeposit(PostDepositCommand command);

    ReconciliationReport reconcileAllBalances();
}
