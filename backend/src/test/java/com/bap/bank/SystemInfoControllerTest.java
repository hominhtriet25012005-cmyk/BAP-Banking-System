package com.bap.bank;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bap.bank.audit.AuditFacade;
import com.bap.bank.identity.internal.infrastructure.SecurityConfig;
import com.bap.bank.shared.error.GlobalExceptionHandler;
import com.bap.bank.shared.web.SystemInfoController;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** Kiểm tra API thông tin hệ thống và hành vi của bộ lọc bảo mật trong MVC. */
@WebMvcTest(SystemInfoController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class})
class SystemInfoControllerTest {

    // Chạy bộ lọc bảo mật thật trong kiểm thử MVC mà không nạp tầng lưu trữ hay khóa ký JWT.
    @MockitoBean
    private AuditFacade audit;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @MockitoBean
    private JwtAuthenticationConverter jwtAuthenticationConverter;

    @Autowired
    private MockMvc mvc;

    @Test
    void exposesSimulationInfoWithoutAuthentication() throws Exception {
        // Dùng bộ lọc bảo mật thật để phát hiện thay đổi vô tình yêu cầu đăng nhập đối với API kiểm tra kết nối công khai.
        mvc.perform(get("/api/v1/system/info"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.service").value("BAP Bank"))
                .andExpect(jsonPath("$.simulated").value(true))
                .andExpect(jsonPath("$.currency").value("VND"))
                .andExpect(jsonPath("$.displayTimezone").value("Asia/Ho_Chi_Minh"))
                .andExpect(jsonPath("$.serverTimeUtc").isNotEmpty());
    }

    @Test
    void requiresBearerAuthenticationForIdentityLookup() throws Exception {
        // Khi thiếu thông tin xác thực, Spring Security dùng điểm xử lý lỗi xác thực và không ghi sự kiện 403.
        mvc.perform(get("/api/v1/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errorCode").value("UNAUTHORIZED"));

        verifyNoInteractions(audit);
    }
}
