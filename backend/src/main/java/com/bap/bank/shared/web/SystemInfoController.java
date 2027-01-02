package com.bap.bank.shared.web;

import java.time.Instant;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Cung cấp API công khai để kiểm tra kết nối đến máy chủ mà không cần đăng nhập hay truy vấn cơ sở dữ liệu. */
@RestController
public class SystemInfoController {

    @GetMapping("/api/v1/system/info")
    SystemInfo info() {
        // Trả thời gian máy chủ theo UTC để ứng dụng khách định dạng theo múi giờ hiển thị.
        return new SystemInfo("BAP Bank", true, "VND", "Asia/Ho_Chi_Minh", Instant.now());
    }

    record SystemInfo(String service, boolean simulated, String currency, String displayTimezone,
                      Instant serverTimeUtc) {}
}
