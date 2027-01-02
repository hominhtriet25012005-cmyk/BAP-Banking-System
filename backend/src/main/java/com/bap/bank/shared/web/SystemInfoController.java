package com.bap.bank.shared.web;

import java.time.Instant;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Exposes a public connectivity probe that needs neither credentials nor a database query. */
@RestController
public class SystemInfoController {

    @GetMapping("/api/v1/system/info")
    SystemInfo info() {
        // Keep server time in UTC and let the client format it for the display timezone.
        return new SystemInfo("BAP Bank", true, "VND", "Asia/Ho_Chi_Minh", Instant.now());
    }

    record SystemInfo(String service, boolean simulated, String currency, String displayTimezone,
                      Instant serverTimeUtc) {}
}
