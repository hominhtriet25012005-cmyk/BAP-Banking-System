package com.bap.bank.identity.internal.web;

import com.bap.bank.identity.AuthenticatedPrincipal;
import com.bap.bank.identity.internal.application.IdentityService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Xử lý đăng nhập và trả thông tin người gọi từ token. Mô-đun Customer phụ trách đăng ký. */
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final IdentityService identities;

    public AuthController(IdentityService identities) {
        this.identities = identities;
    }

    @PostMapping("/login")
    public ResponseEntity<LoginResponse> login(@Valid @RequestBody LoginRequest credentials,
            HttpServletRequest request) {
        var result = identities.login(credentials.email(), credentials.password(), request.getRemoteAddr());
        // Ngăn bộ nhớ đệm dùng chung lưu token truy cập.
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(
                new LoginResponse(result.accessToken(), "Bearer", result.expiresInSeconds(), result.user()));
    }

    @GetMapping("/me")
    public AuthenticatedPrincipal me(Authentication authentication) {
        // Lấy danh tính người gọi của API này từ token đã xác minh.
        return AuthenticatedPrincipal.from(authentication);
    }
}
