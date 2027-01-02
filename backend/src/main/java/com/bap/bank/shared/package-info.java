/** Giữ các hợp đồng dùng chung độc lập để các mô-đun nghiệp vụ có thể dùng mà không tạo phụ thuộc vòng. */
@ApplicationModule(allowedDependencies = {})
package com.bap.bank.shared;

import org.springframework.modulith.ApplicationModule;
