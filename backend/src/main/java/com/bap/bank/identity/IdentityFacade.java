package com.bap.bank.identity;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;

/** Cho phép mô-đun khác tra cứu hoặc tạo danh tính qua API, giữ phần lưu thông tin đăng nhập trong Identity. */
public interface IdentityFacade {

    // Tạo danh tính trong giao dịch của bên gọi để tài khoản và hồ sơ được lưu cùng nhau.
    UserSummary createCustomerUser(String email, String rawPassword);

    Optional<UserSummary> findUserById(Long userId);

    // Trả kết quả theo mã danh tính để bên gọi ghép dữ liệu trong bộ nhớ sau một truy vấn.
    Map<Long, UserSummary> findUsersByIds(Collection<Long> userIds);
}
