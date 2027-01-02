package com.bap.bank.shared.error;

import org.springframework.http.HttpStatus;

/** Chứa mã lỗi API ổn định và chi tiết an toàn để trả về cho ứng dụng khách. */
public class BapDomainException extends RuntimeException {

    private final HttpStatus status;
    private final String errorCode;
    private final String detail;

    public BapDomainException(HttpStatus status, String errorCode, String detail) {
        super(detail);
        this.status = status;
        this.errorCode = errorCode;
        this.detail = detail;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public String getDetail() {
        return detail;
    }
}
