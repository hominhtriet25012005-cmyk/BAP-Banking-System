/** Mô-đun Audit quản lý nhật ký kiểm toán và nhận mã tham chiếu logic để tránh phụ thuộc vào mô-đun sở hữu chúng. */
@ApplicationModule(allowedDependencies = {"shared :: error", "shared :: web"})
package com.bap.bank.audit;

import org.springframework.modulith.ApplicationModule;
