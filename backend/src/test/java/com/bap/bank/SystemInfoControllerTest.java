package com.bap.bank;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bap.bank.shared.config.SecurityConfig;
import com.bap.bank.shared.error.GlobalExceptionHandler;
import com.bap.bank.shared.web.SystemInfoController;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(SystemInfoController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class})
class SystemInfoControllerTest {

    @Autowired
    private MockMvc mvc;

    @Test
    void exposesSimulationInfoWithoutAuthentication() throws Exception {
        // Exercise the real security filters so a future auth change cannot close the public probe.
        mvc.perform(get("/api/v1/system/info"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.service").value("BAP Bank"))
                .andExpect(jsonPath("$.simulated").value(true))
                .andExpect(jsonPath("$.currency").value("VND"))
                .andExpect(jsonPath("$.displayTimezone").value("Asia/Ho_Chi_Minh"))
                .andExpect(jsonPath("$.serverTimeUtc").isNotEmpty());
    }
}
