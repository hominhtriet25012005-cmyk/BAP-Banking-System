package com.bap.bank.account;

import java.util.List;
import java.util.Optional;

/** Cung cấp mã tài khoản và dữ liệu đã khóa để giao dịch liên mô-đun kiểm tra trạng thái nhất quán. */
public interface AccountFacade {

    LockedAccount lockAccountForUpdate(Long accountId);

    // Trả tài khoản theo thứ tự khóa tăng dần để các giao dịch không khóa chéo.
    List<LockedAccount> lockAccountsForUpdateInOrder(Long firstId, Long secondId);

    // Chỉ lấy mã để lần đọc có khóa sau đó nạp trạng thái tài khoản hiện hành.
    Optional<Long> findAccountIdByAccountNumberScalar(String accountNumber);

    List<Long> findAccountIdsByCustomerId(Long customerId);
}
