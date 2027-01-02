// Customer tự lưu hồ sơ và lấy dữ liệu danh tính qua API công khai của mô-đun Identity.
@ApplicationModule(allowedDependencies = {"identity", "shared :: error", "shared :: web"})
package com.bap.bank.customer;

import org.springframework.modulith.ApplicationModule;
