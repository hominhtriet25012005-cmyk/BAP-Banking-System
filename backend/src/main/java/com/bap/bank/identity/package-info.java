/** Quản lý thông tin đăng nhập và xác thực. Chỉ phụ thuộc vào Audit và các kiểu lỗi dùng chung. */
@ApplicationModule(allowedDependencies = {"audit", "shared :: error"})
package com.bap.bank.identity;

import org.springframework.modulith.ApplicationModule;
