package com.bap.bank.identity.internal.web;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Nhận thông tin đăng nhập từ JSON và loại mật khẩu khỏi dữ liệu JSON trả về. */
public record LoginRequest(@NotBlank @Size(max = 191) String email,
        @NotBlank @JsonProperty(access = JsonProperty.Access.WRITE_ONLY) String password) {

    @Override
    public String toString() {
        return "LoginRequest[credentials=<redacted>]";
    }
}
