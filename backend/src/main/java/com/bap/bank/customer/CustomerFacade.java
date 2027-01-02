package com.bap.bank.customer;

public interface CustomerFacade {

    // Cho phép mô-đun khác tra cứu chủ sở hữu qua API, giữ phần lưu hồ sơ bên trong mô-đun Customer.
    Long findCustomerIdByUserId(Long userId);

    CustomerSummary findCustomerSummaryByUserId(Long userId);
}
